package tn.chifaa.api.staff;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.ApiException;
import tn.chifaa.api.security.Access;
import tn.chifaa.api.security.PhoneVault;

/** B5 and B6. Requests from users, incidents, consents, identities and the access log. */
@Tag(name = "B5-B6 Data steward")
@RestController
@RequestMapping("/staff")
public class DataStewardController {

    public record DataRequest(String requestId, UUID userPid, String handledBy, String recordType, LocalDate receivedAt,
                              LocalDate closedAt, String outcome, boolean inpdpNotified) {
    }

    public record IncidentBody(@NotBlank String outcome, boolean inpdpNotified) {
    }

    public record CloseBody(@NotBlank String outcome) {
    }

    public record Identity(String phoneNumber, String displayName) {
    }

    public record Consent(String consentId, UUID userPid, String consentPurpose, String consentVersion,
                          String consentStatus, OffsetDateTime givenAt, OffsetDateTime withdrawnAt, String captureMethod) {
    }

    public record LogEntry(OffsetDateTime accessedAt, String staffId, String action, String tableName, String recordRef,
                           String purpose) {
    }

    private final JdbcClient db;
    private final AccessLog log;
    private final PhoneVault vault;

    DataStewardController(JdbcClient db, AccessLog log, PhoneVault vault) {
        this.db = db;
        this.log = log;
        this.vault = vault;
    }

    @Access.Staff(Access.DATA_STEWARD)
    @GetMapping("/requests")
    List<DataRequest> requests() {
        return db.sql("SELECT * FROM data_requests ORDER BY closed_at IS NOT NULL, received_at DESC, request_id DESC")
                .query(DataRequest.class).list();
    }

    @Access.Staff(Access.DATA_STEWARD)
    @PostMapping("/requests/incident")
    @ResponseStatus(HttpStatus.CREATED)
    void reportIncident(@RequestAttribute Access.StaffCaller staff, @Valid @RequestBody IncidentBody body) {
        db.sql("""
                INSERT INTO data_requests (handled_by, record_type, received_at, outcome, inpdp_notified)
                VALUES (?, 'Incident / breach', CURRENT_DATE, ?, ?)""")
                .params(staff.id(), body.outcome(), body.inpdpNotified()).update();
    }

    /** The only door to a real identity: one open request, one stated purpose, one line in the log. */
    @Access.Staff(Access.DATA_STEWARD)
    @GetMapping("/requests/{id}/identity")
    @Transactional
    Identity identity(@RequestAttribute Access.StaffCaller staff, @PathVariable String id, @RequestParam String purpose) {
        DataRequest request = open(id);
        log.write(staff, "Read", "identities", id, purpose);
        return db.sql("SELECT * FROM identities WHERE user_pid = ?").param(request.userPid())
                .query((row, n) -> new Identity(vault.decrypt(row.getBytes("phone_number_enc")),
                        vault.decrypt(row.getBytes("display_name_enc"))))
                .optional().orElseThrow(() -> ApiException.notFound("Identity"));
    }

    @Access.Staff(Access.DATA_STEWARD)
    @PostMapping("/requests/{id}/close")
    @Transactional
    void close(@RequestAttribute Access.StaffCaller staff, @PathVariable String id, @Valid @RequestBody CloseBody body) {
        open(id);
        db.sql("UPDATE data_requests SET closed_at = CURRENT_DATE, handled_by = ?, outcome = ? WHERE request_id = ?")
                .params(staff.id(), body.outcome(), id).update();
    }

    /** The foreign keys do the work: personal data goes, proofs stay without a link to the person. */
    @Access.Staff(Access.DATA_STEWARD)
    @PostMapping("/requests/{id}/delete-account")
    @Transactional
    void deleteAccount(@RequestAttribute Access.StaffCaller staff, @PathVariable String id) {
        DataRequest request = open(id);
        if (!request.recordType().equals("Deletion request")) {
            throw ApiException.conflict("not_a_deletion", "This request does not ask for a deletion");
        }
        log.write(staff, "Delete", "users", id, "Support");
        db.sql("UPDATE data_requests SET closed_at = CURRENT_DATE, handled_by = ?, outcome = 'Compte supprimé' WHERE request_id = ?")
                .params(staff.id(), id).update();
        db.sql("DELETE FROM users WHERE user_pid = ?").param(request.userPid()).update();
    }

    @Access.Staff(Access.DATA_STEWARD)
    @GetMapping("/consents")
    List<Consent> consents(@RequestAttribute Access.StaffCaller staff) {
        log.write(staff, "Read", "consents", "register", "Audit");
        return db.sql("SELECT * FROM consents ORDER BY given_at DESC LIMIT 200").query(Consent.class).list();
    }

    @Access.Staff({Access.DATA_STEWARD, Access.ADMIN})
    @GetMapping("/access-log")
    List<LogEntry> accessLog() {
        return db.sql("SELECT * FROM access_log ORDER BY accessed_at DESC LIMIT 200").query(LogEntry.class).list();
    }

    private DataRequest open(String id) {
        DataRequest request = db.sql("SELECT * FROM data_requests WHERE request_id = ? FOR UPDATE").param(id)
                .query(DataRequest.class).optional().orElseThrow(() -> ApiException.notFound("Request"));
        if (request.closedAt() != null) {
            throw ApiException.conflict("already_closed", "This request is closed");
        }
        return request;
    }
}
