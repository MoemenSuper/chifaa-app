package tn.chifaa.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.companion.Companion;
import tn.chifaa.api.companion.Text;
import tn.chifaa.api.security.Access;

/** M5. Companion: conversations, messages, ratings, and the safety event raised by a distress keyword. */
@Tag(name = "M5 Companion")
@RestController
public class ChatController {

    public record Message(UUID messageId, String senderRole, OffsetDateTime messageTimestamp, String messageText,
                          String detectedLanguage, String topicTag, boolean distressFlag, String contentId,
                          Integer userFeedback) {
    }

    /** sessionId is null for the first message of a conversation. */
    public record Question(UUID sessionId, @NotBlank @Size(max = 1000) String text) {
    }

    public record Exchange(UUID sessionId, Message question, Message reply, Companion.Kind kind, String contentTitle) {
    }

    public record Session(UUID sessionId, OffsetDateTime startedAt, String firstMessage, int messageCount) {
    }

    public record Rating(@Min(1) @Max(5) int rating) {
    }

    public record HelpResource(String nameFr, String nameAr, String detailFr, String detailAr, String phone) {
    }

    public record HelpFile(String status, List<HelpResource> resources) {
    }

    private final JdbcClient db;
    private final Companion companion;
    private final HelpFile help;

    ChatController(JdbcClient db, Companion companion, ObjectMapper json) throws IOException {
        this.db = db;
        this.companion = companion;
        this.help = json.readValue(new ClassPathResource("companion/help_resources.json").getInputStream(), HelpFile.class);
    }

    @Access.Public
    @GetMapping("/help-resources")
    List<HelpResource> help() {
        return help.resources();
    }

    @Access.User
    @PostMapping("/chat/messages")
    @Transactional
    Exchange ask(@RequestAttribute Access.UserCaller user, @Valid @RequestBody Question body) {
        long start = System.nanoTime();
        UUID session = body.sessionId() == null ? open(user) : owned(user, body.sessionId());
        List<ContentController.Content> library = ContentController.visible(db);
        String preferred = db.sql("SELECT preferred_language FROM users WHERE user_pid = ?").param(user.pid())
                .query(String.class).single();
        Companion.Answer answer = companion.answer(body.text(), preferred, library);
        boolean distress = answer.kind() == Companion.Kind.DISTRESS;

        // Asking again right after "I found nothing" means the question was rephrased.
        boolean rephrased = db.sql("""
                        SELECT COALESCE((SELECT content_id IS NULL AND topic_tag IS NULL FROM messages
                                         WHERE session_id = ? AND sender_role = 'AI'
                                         ORDER BY message_timestamp DESC LIMIT 1), FALSE)""")
                .param(session).query(Boolean.class).single();
        Message question = db.sql("""
                        INSERT INTO messages (session_id, sender_role, message_timestamp, message_text,
                                              detected_language, topic_tag, distress_flag, rephrase_flag)
                        VALUES (?, 'User', clock_timestamp(), ?, ?, ?, ?, ?) RETURNING *""")
                .params(session, body.text(), Text.detectLanguage(body.text()), answer.topic(), distress, rephrased)
                .query(Message.class).single();
        if (distress) {
            db.sql("""
                    INSERT INTO safety_events (user_pid, session_id, trigger_type, severity, flagged_at)
                    VALUES (?, ?, ?, ?, now())""")
                    .params(user.pid(), session, answer.trigger(), answer.severity()).update();
        }
        int latency = (int) ((System.nanoTime() - start) / 1_000_000);
        Message reply = db.sql("""
                        INSERT INTO messages (session_id, content_id, sender_role, message_timestamp, message_text,
                                              detected_language, topic_tag, response_latency_ms, kb_version)
                        VALUES (?, ?, 'AI', clock_timestamp(), ?, ?, ?, ?, ?) RETURNING *""")
                .params(session, answer.content() == null ? null : answer.content().contentId(), answer.text(),
                        answer.language(), answer.topic(), latency, version(library))
                .query(Message.class).single();
        return new Exchange(session, question, reply, answer.kind(),
                answer.content() == null ? null : answer.content().title());
    }

    @Access.User
    @GetMapping("/chat/sessions")
    List<Session> sessions(@RequestAttribute Access.UserCaller user) {
        return db.sql("""
                        SELECT s.session_id, s.started_at, count(*)::int AS message_count,
                               (array_agg(left(m.message_text, 120) ORDER BY m.message_timestamp))[1] AS first_message
                        FROM chat_sessions s JOIN messages m USING (session_id)
                        WHERE s.user_pid = ? GROUP BY s.session_id ORDER BY s.started_at DESC""")
                .param(user.pid()).query(Session.class).list();
    }

    @Access.User
    @GetMapping("/chat/sessions/{id}")
    List<Message> messages(@RequestAttribute Access.UserCaller user, @PathVariable UUID id) {
        return db.sql("SELECT * FROM messages WHERE session_id = ? ORDER BY message_timestamp")
                .param(owned(user, id)).query(Message.class).list();
    }

    @Access.User
    @PostMapping("/chat/messages/{id}/feedback")
    void rate(@RequestAttribute Access.UserCaller user, @PathVariable UUID id, @Valid @RequestBody Rating body) {
        int changed = db.sql("""
                UPDATE messages SET user_feedback = ? WHERE message_id = ? AND sender_role <> 'User'
                  AND session_id IN (SELECT session_id FROM chat_sessions WHERE user_pid = ?)""")
                .params(body.rating(), id, user.pid()).update();
        if (changed == 0) {
            throw ApiException.notFound("Answer");
        }
    }

    private UUID open(Access.UserCaller user) {
        db.sql("UPDATE chat_sessions SET ended_at = now() WHERE user_pid = ? AND ended_at IS NULL").param(user.pid()).update();
        return db.sql("INSERT INTO chat_sessions (user_pid, channel, started_at) VALUES (?, 'App', now()) RETURNING session_id")
                .param(user.pid()).query(UUID.class).single();
    }

    /** Someone else's conversation answers "not found", so its existence is not revealed. */
    private UUID owned(Access.UserCaller user, UUID session) {
        return db.sql("SELECT session_id FROM chat_sessions WHERE session_id = ? AND user_pid = ?")
                .params(session, user.pid()).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.notFound("Conversation"));
    }

    /** The library has the date of its latest review as version number. */
    private static String version(List<ContentController.Content> library) {
        return library.stream().map(ContentController.Content::reviewDate).max(LocalDate::compareTo)
                .map(d -> "KB-" + d.format(DateTimeFormatter.BASIC_ISO_DATE)).orElse(null);
    }
}
