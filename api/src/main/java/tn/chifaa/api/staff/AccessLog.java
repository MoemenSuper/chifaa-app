package tn.chifaa.api.staff;

import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tn.chifaa.api.ApiException;
import tn.chifaa.api.security.Access;

/** B6. Writes who saw what, when and why. Called by the endpoints themselves, so nobody can forget to fill it in. */
@Component
public class AccessLog {
    private static final Set<String> PURPOSES =
            Set.of("Safety follow-up", "Support", "Analysis", "Maintenance", "Audit", "Other");

    private final JdbcClient db;

    AccessLog(JdbcClient db) {
        this.db = db;
    }

    public void write(Access.StaffCaller staff, String action, String table, String record, String purpose) {
        if (!PURPOSES.contains(purpose)) {
            throw ApiException.badRequest("purpose_required", "State a valid purpose");
        }
        db.sql("INSERT INTO access_log (staff_id, table_name, record_ref, action, purpose) VALUES (?, ?, ?, ?, ?)")
                .params(staff.id(), table, record, action, purpose).update();
    }
}
