package tn.chifaa.api;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.companion.Text;
import tn.chifaa.api.security.Access;

/** M4. Library. Reads visible_kb_items only: approved and not expired. */
@Tag(name = "M4 Library")
@RestController
@RequestMapping("/contents")
public class ContentController {

    public record Summary(String contentId, String title, String topic, String language, boolean isFictional) {
    }

    public record Content(String contentId, String title, String topic, String language, String contentText,
                          String sourceType, String sourceReference, String evidenceLevel, String contentVersion,
                          LocalDate reviewDate, LocalDate expiryDate, boolean isFictional) {
    }

    private final JdbcClient db;

    ContentController(JdbcClient db) {
        this.db = db;
    }

    @Access.User
    @GetMapping
    List<Summary> list(@RequestParam(required = false) String language, @RequestParam(required = false) String topic,
                       @RequestParam(required = false) String q) {
        String wanted = Text.normalize(q == null ? "" : q);
        // ponytail: the keyword is compared in Java so that "fatigué" finds "fatigue" and أ finds ا.
        // Fine for a few thousand sheets; use PostgreSQL full-text search beyond that.
        return visible(db).stream()
                .filter(c -> language == null || c.language().equals(language))
                .filter(c -> topic == null || c.topic().equals(topic))
                .filter(c -> wanted.isEmpty() || Text.normalize(c.title() + " " + c.contentText()).contains(wanted))
                .map(c -> new Summary(c.contentId(), c.title(), c.topic(), c.language(), c.isFictional()))
                .toList();
    }

    @Access.User
    @GetMapping("/{id}")
    Content read(@PathVariable String id) {
        return db.sql("SELECT * FROM visible_kb_items WHERE content_id = ?").param(id).query(Content.class).optional()
                .orElseThrow(() -> ApiException.notFound("Sheet"));
    }

    static List<Content> visible(JdbcClient db) {
        return db.sql("SELECT * FROM visible_kb_items ORDER BY topic, title").query(Content.class).list();
    }
}
