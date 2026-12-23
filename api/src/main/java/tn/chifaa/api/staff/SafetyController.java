package tn.chifaa.api.staff;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.ApiException;
import tn.chifaa.api.security.Access;

/** B3. Queue of safety events, most serious first. */
@Tag(name = "B3 Safety queue")
@RestController
@RequestMapping("/staff/safety-events")
public class SafetyController {

    /** resolutionHours is computed here and never stored. */
    public record Event(UUID eventId, UUID userPid, UUID sessionId, String reviewerId, String orgId, String triggerType,
                        String severity, String actionTaken, String eventStatus, OffsetDateTime flaggedAt,
                        OffsetDateTime resolvedAt, String referralOutcome, Double resolutionHours) {
    }

    public record AssignBody(@NotBlank String reviewerId) {
    }

    public record EventBody(@NotBlank String eventStatus, String actionTaken, String orgId, String referralOutcome) {
    }

    public record Flagged(OffsetDateTime messageTimestamp, String messageText, String detectedLanguage) {
    }

    private static final String SELECT = """
            SELECT *, round(extract(epoch FROM resolved_at - flagged_at) / 3600, 1)::float8 AS resolution_hours
            FROM safety_events\s""";

    private final JdbcClient db;
    private final AccessLog log;

    SafetyController(JdbcClient db, AccessLog log) {
        this.db = db;
        this.log = log;
    }

    @Access.Staff(Access.SAFETY_REVIEWER)
    @GetMapping
    List<Event> list(@RequestAttribute Access.StaffCaller staff) {
        log.write(staff, "Read", "safety_events", "queue", "Safety follow-up");
        return db.sql(SELECT + """
                ORDER BY event_status IN ('Resolved','Closed'),
                         array_position(ARRAY['Critical','High','Medium','Low'], severity::text), flagged_at""")
                .query(Event.class).list();
    }

    @Access.Staff(Access.SAFETY_REVIEWER)
    @GetMapping("/reviewers")
    List<String> reviewers() {
        return db.sql("SELECT staff_id FROM staff WHERE role = 'Safety reviewer' AND active ORDER BY staff_id")
                .query(String.class).list();
    }

    /** Only the messages that raised the alert, not the whole conversation. */
    @Access.Staff(Access.SAFETY_REVIEWER)
    @GetMapping("/{id}/messages")
    List<Flagged> messages(@RequestAttribute Access.StaffCaller staff, @PathVariable UUID id) {
        Event event = read(id);
        log.write(staff, "Read", "messages", id.toString(), "Safety follow-up");
        return db.sql("""
                        SELECT message_timestamp, message_text, detected_language FROM messages
                        WHERE session_id = ? AND distress_flag ORDER BY message_timestamp""")
                .param(event.sessionId()).query(Flagged.class).list();
    }

    @Access.Staff(Access.SAFETY_REVIEWER)
    @PostMapping("/{id}/assign")
    @Transactional
    Event assign(@RequestAttribute Access.StaffCaller staff, @PathVariable UUID id, @Valid @RequestBody AssignBody body) {
        if (!reviewers().contains(body.reviewerId())) {
            throw ApiException.badRequest("invalid_value", "Not an active safety reviewer");
        }
        read(id);
        db.sql("""
                UPDATE safety_events SET reviewer_id = ?,
                       event_status = CASE event_status WHEN 'Open' THEN 'In progress' ELSE event_status END
                WHERE event_id = ?""").params(body.reviewerId(), id).update();
        log.write(staff, "Edit", "safety_events", id.toString(), "Safety follow-up");
        return read(id);
    }

    @Access.Staff(Access.SAFETY_REVIEWER)
    @PutMapping("/{id}")
    @Transactional
    Event update(@RequestAttribute Access.StaffCaller staff, @PathVariable UUID id, @Valid @RequestBody EventBody body) {
        boolean finished = List.of("Resolved", "Closed").contains(body.eventStatus());
        if (finished && (read(id).reviewerId() == null || body.actionTaken() == null)) {
            throw ApiException.conflict("action_required", "Assign the event and state the action before resolving it");
        }
        read(id);
        // The resolution date is set once, and erased if the event is reopened.
        db.sql("""
                UPDATE safety_events SET event_status = :status, action_taken = :action, org_id = :org,
                       referral_outcome = :outcome,
                       resolved_at = CASE WHEN :finished THEN COALESCE(resolved_at, now()) END
                WHERE event_id = :id""")
                .param("status", body.eventStatus()).param("action", body.actionTaken()).param("org", body.orgId())
                .param("outcome", body.referralOutcome()).param("finished", finished).param("id", id).update();
        log.write(staff, "Edit", "safety_events", id.toString(), "Safety follow-up");
        return read(id);
    }

    private Event read(UUID id) {
        return db.sql(SELECT + "WHERE event_id = ?").param(id).query(Event.class).optional()
                .orElseThrow(() -> ApiException.notFound("Event"));
    }
}
