package tn.chifaa.api.staff;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.ApiException;
import tn.chifaa.api.security.Access;

/** B2. The content team writes, the clinical reviewer approves. Nobody can do both. */
@Tag(name = "B2 Content approval")
@RestController
@RequestMapping("/staff")
public class ReviewController {

    public record Sheet(String contentId, String title, String topic, String contentText, String language,
                        String sourceType, String sourceReference, String evidenceLevel, String localApplicability,
                        String contentVersion, String approvalStatus, String clinicalReviewer, LocalDate reviewDate,
                        LocalDate expiryDate, String supersededBy, boolean isFictional) {
    }

    public record SheetBody(@NotBlank @Size(max = 200) String title, @NotBlank @Size(max = 50) String topic,
                            @NotBlank String contentText, @NotBlank String language, @NotBlank String sourceType,
                            @NotBlank String sourceReference) {
    }

    public record Approval(@NotNull @Future LocalDate expiryDate, @NotBlank String evidenceLevel,
                           @NotBlank String localApplicability) {
    }

    /** A question and its answer, without any link to the person. */
    public record RatedAnswer(UUID messageId, OffsetDateTime messageTimestamp, String question, String answer,
                              String contentId, Integer userFeedback) {
    }

    private final JdbcClient db;
    private final AccessLog log;

    ReviewController(JdbcClient db, AccessLog log) {
        this.db = db;
        this.log = log;
    }

    @Access.Staff({Access.CONTENT_TEAM, Access.CLINICAL_REVIEWER})
    @GetMapping("/contents")
    List<Sheet> list() {
        return db.sql("""
                SELECT * FROM kb_items
                ORDER BY array_position(ARRAY['Draft','Clinically approved','Retired'], approval_status::text),
                         content_id DESC""").query(Sheet.class).list();
    }

    @Access.Staff(Access.CONTENT_TEAM)
    @PostMapping("/contents")
    @ResponseStatus(HttpStatus.CREATED)
    Sheet create(@Valid @RequestBody SheetBody body) {
        return insert(body, "v1.0");
    }

    /**
     * A draft is edited in place. Editing an approved sheet creates a new draft version instead:
     * readers keep the approved text until the new one is approved.
     */
    @Access.Staff(Access.CONTENT_TEAM)
    @PutMapping("/contents/{id}")
    @Transactional
    Sheet edit(@PathVariable String id, @Valid @RequestBody SheetBody body) {
        Sheet current = lock(id);
        if (current.approvalStatus().equals("Draft")) {
            return db.sql("""
                            UPDATE kb_items SET title = ?, topic = ?, content_text = ?, language = ?, source_type = ?,
                                                source_reference = ? WHERE content_id = ? RETURNING *""")
                    .params(body.title(), body.topic(), body.contentText(), body.language(), body.sourceType(),
                            body.sourceReference(), id).query(Sheet.class).single();
        }
        if (current.approvalStatus().equals("Retired") || current.supersededBy() != null) {
            throw ApiException.conflict("newer_version_exists", "This sheet is retired or already has a newer version");
        }
        String[] version = current.contentVersion().substring(1).split("\\.");
        Sheet next = insert(body, "v" + version[0] + "." + (Integer.parseInt(version[1]) + 1));
        db.sql("UPDATE kb_items SET superseded_by = ? WHERE content_id = ?").params(next.contentId(), id).update();
        return next;
    }

    @Access.Staff(Access.CLINICAL_REVIEWER)
    @PostMapping("/contents/{id}/approve")
    @Transactional
    Sheet approve(@RequestAttribute Access.StaffCaller staff, @PathVariable String id, @Valid @RequestBody Approval body) {
        if (!lock(id).approvalStatus().equals("Draft")) {
            throw ApiException.conflict("not_a_draft", "Only a draft can be approved");
        }
        Sheet approved = db.sql("""
                        UPDATE kb_items SET approval_status = 'Clinically approved', clinical_reviewer = ?,
                               review_date = CURRENT_DATE, expiry_date = ?, evidence_level = ?, local_applicability = ?
                        WHERE content_id = ? RETURNING *""")
                .params(staff.id(), body.expiryDate(), body.evidenceLevel(), body.localApplicability(), id)
                .query(Sheet.class).single();
        db.sql("UPDATE kb_items SET approval_status = 'Retired' WHERE superseded_by = ?").param(id).update();
        return approved;
    }

    @Access.Staff(Access.CLINICAL_REVIEWER)
    @PostMapping("/contents/{id}/retire")
    @Transactional
    void retire(@PathVariable String id) {
        lock(id);
        db.sql("UPDATE kb_items SET approval_status = 'Retired' WHERE content_id = ?").param(id).update();
        // If a refused draft was meant to replace a sheet, that sheet can be edited again.
        db.sql("UPDATE kb_items SET superseded_by = NULL WHERE superseded_by = ? AND approval_status = 'Clinically approved'")
                .param(id).update();
    }

    /** Lets the clinician judge the companion's answers, worst ratings first. */
    @Access.Staff(Access.CLINICAL_REVIEWER)
    @GetMapping("/answers")
    List<RatedAnswer> answers(@RequestAttribute Access.StaffCaller staff) {
        log.write(staff, "Read", "messages", "rated answers", "Analysis");
        return db.sql("""
                SELECT a.message_id, a.message_timestamp, q.message_text AS question, a.message_text AS answer,
                       a.content_id, a.user_feedback
                FROM messages a
                CROSS JOIN LATERAL (SELECT message_text FROM messages q
                                    WHERE q.session_id = a.session_id AND q.sender_role = 'User'
                                      AND q.message_timestamp <= a.message_timestamp AND NOT q.distress_flag
                                    ORDER BY q.message_timestamp DESC LIMIT 1) q
                WHERE a.sender_role = 'AI' AND a.user_feedback IS NOT NULL
                ORDER BY a.user_feedback, a.message_timestamp DESC LIMIT 100""").query(RatedAnswer.class).list();
    }

    private Sheet insert(SheetBody body, String version) {
        return db.sql("""
                        INSERT INTO kb_items (title, topic, content_text, language, source_type, source_reference, content_version)
                        VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING *""")
                .params(body.title(), body.topic(), body.contentText(), body.language(), body.sourceType(),
                        body.sourceReference(), version).query(Sheet.class).single();
    }

    /** FOR UPDATE: two people pressing a button at the same time are handled one after the other. */
    private Sheet lock(String id) {
        return db.sql("SELECT * FROM kb_items WHERE content_id = ? FOR UPDATE").param(id).query(Sheet.class).optional()
                .orElseThrow(() -> ApiException.notFound("Sheet"));
    }
}
