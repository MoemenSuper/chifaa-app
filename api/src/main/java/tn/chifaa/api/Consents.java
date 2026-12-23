package tn.chifaa.api;

import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tn.chifaa.api.security.Access;

/** Records an agreement. Each new agreement is a new row, so the history stays complete. */
@Component
public class Consents {
    private static final Set<String> ASKED_IN_APP = Set.of(Access.SERVICE, Access.HEALTH, Access.SURVEY);

    private final JdbcClient db;
    private final Settings settings;

    Consents(JdbcClient db, Settings settings) {
        this.db = db;
        this.settings = settings;
    }

    public void give(UUID pid, String purpose, String version) {
        if (!ASKED_IN_APP.contains(purpose)) {
            throw ApiException.badRequest("invalid_value", "Unknown consent purpose");
        }
        // She must have read the current text, not an older one kept by an outdated app.
        if (!settings.consentVersion().equals(version)) {
            throw ApiException.conflict("consent_text_changed", "The consent text changed, show it again");
        }
        db.sql("""
                INSERT INTO consents (user_pid, consent_purpose, consent_version, consent_status, given_at, capture_method)
                VALUES (?, ?, ?, 'Given', now(), 'In-app')""").params(pid, purpose, version).update();
    }
}
