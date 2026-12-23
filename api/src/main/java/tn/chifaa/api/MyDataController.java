package tn.chifaa.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.security.Access;
import tn.chifaa.api.security.PhoneVault;

/** M7. My data: consents, export, requests. Stays open after the service consent is withdrawn. */
@Tag(name = "M7 My data")
@RestController
@RequestMapping("/me")
public class MyDataController {
    private static final Set<String> REQUESTS = Set.of("Access request", "Rectification", "Deletion request");

    public record Consent(String consentId, String consentPurpose, String consentVersion, String consentStatus,
                          OffsetDateTime givenAt, OffsetDateTime withdrawnAt) {
    }

    public record ConsentBody(@NotBlank String consentPurpose, @NotBlank String consentVersion) {
    }

    public record DataRequest(String requestId, String recordType, LocalDate receivedAt, LocalDate closedAt,
                              String outcome) {
    }

    public record RequestBodyType(@NotBlank String recordType) {
    }

    private final JdbcClient db;
    private final Consents consents;
    private final PhoneVault vault;
    private final ObjectMapper json;

    MyDataController(JdbcClient db, Consents consents, PhoneVault vault, ObjectMapper json) {
        this.db = db;
        this.consents = consents;
        this.vault = vault;
        this.json = json;
    }

    @Access.User(evenWithoutService = true)
    @GetMapping("/consents")
    List<Consent> consents(@RequestAttribute Access.UserCaller user) {
        return db.sql("SELECT * FROM consents WHERE user_pid = ? ORDER BY given_at DESC, consent_id DESC")
                .param(user.pid()).query(Consent.class).list();
    }

    @Access.User(evenWithoutService = true)
    @PostMapping("/consents")
    @ResponseStatus(HttpStatus.CREATED)
    void give(@RequestAttribute Access.UserCaller user, @Valid @RequestBody ConsentBody body) {
        consents.give(user.pid(), body.consentPurpose(), body.consentVersion());
    }

    @Access.User(evenWithoutService = true)
    @PostMapping("/consents/{id}/withdraw")
    @Transactional
    void withdraw(@RequestAttribute Access.UserCaller user, @PathVariable String id) {
        int changed = db.sql("""
                UPDATE consents SET consent_status = 'Withdrawn', withdrawn_at = now()
                WHERE consent_id = ? AND user_pid = ? AND consent_status = 'Given'""").params(id, user.pid()).update();
        if (changed == 0) {
            throw ApiException.notFound("Active consent");
        }
        // Applied at once, and traced in the register of requests.
        db.sql("""
                INSERT INTO data_requests (user_pid, record_type, received_at, closed_at, outcome)
                VALUES (?, 'Consent withdrawal', CURRENT_DATE, CURRENT_DATE, ?)""")
                .params(user.pid(), id + " withdrawn in the app").update();
    }

    @Access.User(evenWithoutService = true)
    @GetMapping("/requests")
    List<DataRequest> requests(@RequestAttribute Access.UserCaller user) {
        return db.sql("SELECT * FROM data_requests WHERE user_pid = ? ORDER BY received_at DESC, request_id DESC")
                .param(user.pid()).query(DataRequest.class).list();
    }

    @Access.User(evenWithoutService = true)
    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    DataRequest request(@RequestAttribute Access.UserCaller user, @Valid @RequestBody RequestBodyType body) {
        if (!REQUESTS.contains(body.recordType())) {
            throw ApiException.badRequest("invalid_value", "Unknown request type");
        }
        boolean pending = db.sql("""
                        SELECT EXISTS (SELECT 1 FROM data_requests
                                       WHERE user_pid = ? AND record_type = ? AND closed_at IS NULL)""")
                .params(user.pid(), body.recordType()).query(Boolean.class).single();
        if (pending) {
            throw ApiException.conflict("already_requested", "This request is already being handled");
        }
        return db.sql("""
                        INSERT INTO data_requests (user_pid, record_type, received_at)
                        VALUES (?, ?, CURRENT_DATE) RETURNING *""")
                .params(user.pid(), body.recordType()).query(DataRequest.class).single();
    }

    /** Everything we hold about her, as one JSON file or one CSV file (table, row, field, value). */
    @Access.User(evenWithoutService = true)
    @GetMapping("/export")
    ResponseEntity<byte[]> export(@RequestAttribute Access.UserCaller user,
                                  @RequestParam(defaultValue = "json") String format) throws Exception {
        Map<String, List<Map<String, Object>>> data = collect(user);
        boolean csv = format.equals("csv");
        byte[] file = csv ? toCsv(data).getBytes(StandardCharsets.UTF_8)
                : json.writerWithDefaultPrettyPrinter().writeValueAsBytes(data);
        return ResponseEntity.ok()
                .contentType(csv ? new MediaType("text", "csv", StandardCharsets.UTF_8) : MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=chifaa-export." + (csv ? "csv" : "json"))
                .body(file);
    }

    private Map<String, List<Map<String, Object>>> collect(Access.UserCaller user) {
        Map<String, List<Map<String, Object>>> data = new LinkedHashMap<>();
        data.put("identities", db.sql("SELECT * FROM identities WHERE user_pid = ?").param(user.pid())
                .query((row, n) -> {
                    Map<String, Object> identity = new LinkedHashMap<>();
                    identity.put("phone_number", vault.decrypt(row.getBytes("phone_number_enc")));
                    identity.put("display_name", vault.decrypt(row.getBytes("display_name_enc")));
                    return identity;
                }).list());
        add(data, user, "users", "SELECT * FROM users WHERE user_pid = ?");
        add(data, user, "consents", "SELECT * FROM consents WHERE user_pid = ? ORDER BY given_at");
        boolean health = db.sql("""
                        SELECT EXISTS (SELECT 1 FROM consents WHERE user_pid = ?
                                       AND consent_purpose = 'Health data' AND consent_status = 'Given')""")
                .param(user.pid()).query(Boolean.class).single();
        // The rule "no reading of health tables without consent" has no exception, not even for the export.
        if (health) {
            add(data, user, "health_profiles", """
                    SELECT h.*, (SELECT string_agg(treatment_type, '; ') FROM health_profile_treatments t
                                 WHERE t.user_pid = h.user_pid) AS treatment_types
                    FROM health_profiles h WHERE user_pid = ?""");
            add(data, user, "health_checkins", """
                    SELECT c.*, (SELECT string_agg(side_effect, '; ') FROM checkin_side_effects e
                                 WHERE e.checkin_id = c.checkin_id) AS side_effects_reported
                    FROM health_checkins c WHERE user_pid = ? ORDER BY checkin_date""");
        }
        add(data, user, "chat_sessions", "SELECT * FROM chat_sessions WHERE user_pid = ? ORDER BY started_at");
        add(data, user, "messages", """
                SELECT m.* FROM messages m JOIN chat_sessions USING (session_id)
                WHERE user_pid = ? ORDER BY message_timestamp""");
        add(data, user, "safety_events", """
                SELECT event_id, trigger_type, severity, action_taken, event_status, flagged_at, resolved_at
                FROM safety_events WHERE user_pid = ? ORDER BY flagged_at""");
        add(data, user, "game_attempts", "SELECT * FROM game_attempts WHERE user_pid = ? ORDER BY module_id, attempt_number");
        add(data, user, "survey_responses", """
                SELECT r.*, (SELECT string_agg(need, '; ') FROM survey_unmet_needs n
                             WHERE n.response_id = r.response_id) AS unmet_needs,
                            (SELECT string_agg(source, '; ') FROM survey_support_sources s
                             WHERE s.response_id = r.response_id) AS support_sources
                FROM survey_responses r WHERE user_pid = ? ORDER BY survey_date""");
        add(data, user, "data_requests", """
                SELECT request_id, record_type, received_at, closed_at, outcome
                FROM data_requests WHERE user_pid = ? ORDER BY request_id""");
        return data;
    }

    private void add(Map<String, List<Map<String, Object>>> data, Access.UserCaller user, String table, String sql) {
        List<Map<String, Object>> rows = db.sql(sql).param(user.pid()).query().listOfRows();
        rows.forEach(row -> row.replaceAll((column, value) ->
                value instanceof java.sql.Timestamp t ? t.toInstant().toString()
                        : value == null ? null : value instanceof Number || value instanceof Boolean ? value : value.toString()));
        data.put(table, rows);
    }

    static String toCsv(Map<String, List<Map<String, Object>>> data) {
        // The first character (BOM) tells Excel that the file is UTF-8, otherwise Arabic is unreadable.
        StringBuilder csv = new StringBuilder("\uFEFFtable,row,field,value\r\n");
        data.forEach((table, rows) -> {
            for (int i = 0; i < rows.size(); i++) {
                int number = i + 1;
                rows.get(i).forEach((field, value) -> csv.append(table).append(',').append(number).append(',')
                        .append(field).append(',').append(cell(value)).append("\r\n"));
            }
        });
        return csv.toString();
    }

    private static String cell(Object value) {
        String text = value == null ? "" : value.toString();
        // Excel runs a cell starting with one of these as a formula, and messages are free text.
        if (!(value instanceof Number) && text.matches("(?s)^[=+\\-@\\t\\r].*")) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
