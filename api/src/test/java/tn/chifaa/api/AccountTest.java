package tn.chifaa.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** M1, M2, M7: sign-up, consents, export, deletion. */
class AccountTest extends ApiTest {

    @Test
    void refusesMinorsAndMissingServiceConsent() throws Exception {
        String token = signupToken(newPhone());
        int before = count("SELECT count(*) FROM users");
        assertThat(post(null, "/auth/register", registration(token, false, true, true, true)).error()).isEqualTo("adults_only");
        assertThat(post(null, "/auth/register", registration(token, true, false, true, true)).error())
                .isEqualTo("service_consent_required");
        assertThat(count("SELECT count(*) FROM users")).isEqualTo(before);
    }

    @Test
    void recordsOneConsentPerPurposeWithItsVersion() throws Exception {
        String user = newUser(true, false);
        var consents = get(user, "/me/consents").body();
        assertThat(consents).hasSize(2);
        assertThat(consents.findValuesAsText("consent_purpose")).containsExactlyInAnyOrder("Service use", "Health data");
        assertThat(consents.findValuesAsText("consent_version")).containsOnly("v1.0");
    }

    @Test
    void thePhoneIsStoredOnlyEncrypted() throws Exception {
        String phone = newPhone();
        String user = post(null, "/auth/register", registration(signupToken(phone), true, true, false, false)).body().get("token").asText();
        assertThat(count("SELECT count(*) FROM identities WHERE position(convert_to(?, 'UTF8') IN phone_number_enc) > 0", phone)).isZero();
        assertThat(get(user, "/me").text()).doesNotContain(phone);

        // The same number logs in to the same account, however it is typed.
        String code = post(null, "/auth/code", Map.of("phone", "+216 " + phone)).body().get("code").asText();
        String again = post(null, "/auth/verify", Map.of("phone", phone, "code", code)).body().get("token").asText();
        assertThat(pid(again)).isEqualTo(pid(user));
    }

    @Test
    void fiveWrongCodesBlockTheNumberEvenWithANewCode() throws Exception {
        String phone = newPhone();
        post(null, "/auth/code", Map.of("phone", phone));
        for (int i = 0; i < 5; i++) {
            assertThat(post(null, "/auth/verify", Map.of("phone", phone, "code", "nope")).error()).isEqualTo("wrong_code");
        }
        assertThat(post(null, "/auth/verify", Map.of("phone", phone, "code", "nope")).status()).isEqualTo(429);
        assertThat(post(null, "/auth/code", Map.of("phone", phone)).status()).isEqualTo(429);
    }

    @Test
    void valuesOutsideTheCatalogueAreRefused() throws Exception {
        String user = newUser(false, false);
        var body = Map.of("display_name", "A", "age_band", "12–17", "governorate", "TN-31", "preferred_language", "French");
        assertThat(call(user, "PUT", "/me", body).error()).isEqualTo("invalid_value");
        var elsewhere = Map.of("display_name", "A", "age_band", "18–29", "governorate", "FR-75", "preferred_language", "French");
        assertThat(call(user, "PUT", "/me", elsewhere).error()).isEqualTo("invalid_value");
    }

    @Test
    void withoutHealthConsentTheHealthSpaceIsClosed() throws Exception {
        String user = newUser(false, false);
        assertThat(get(user, "/me/health").error()).isEqualTo("consent_required");
        assertThat(get(user, "/me/health/checkins").error()).isEqualTo("consent_required");
        assertThat(call(user, "PUT", "/me/health", Map.of("cancer_type", "Breast")).status()).isEqualTo(403);
        assertThat(post(user, "/me/health/checkins", Map.of("checkin_date", "2026-01-01", "side_effects", List.of())).status()).isEqualTo(403);
        assertThat(get(user, "/me/survey").error()).isEqualTo("consent_required");
    }

    @Test
    void withdrawingHealthConsentClosesTheDoorAndTheExport() throws Exception {
        String user = newUser(true, false);
        post(user, "/me/health/checkins", Map.of("checkin_date", "2026-01-01", "side_effects", List.of("Fatigue")));
        assertThat(get(user, "/me/export").text()).contains("Fatigue");

        assertThat(post(user, "/me/consents/" + consentId(user, "Health data") + "/withdraw", null).status()).isEqualTo(200);
        assertThat(get(user, "/me/health/checkins").status()).isEqualTo(403);
        assertThat(get(user, "/me/export").text()).doesNotContain("Fatigue", "health_checkins");
        assertThat(get(user, "/contents").status()).isEqualTo(200);

        // She changes her mind: a new consent row is added, the old one stays.
        post(user, "/me/consents", Map.of("consent_purpose", "Health data", "consent_version", "v1.0"));
        assertThat(get(user, "/me/health/checkins").body()).hasSize(1);
        assertThat(count("SELECT count(*) FROM consents WHERE user_pid = ? AND consent_purpose = 'Health data'", pid(user))).isEqualTo(2);
    }

    @Test
    void afterWithdrawingServiceConsentOnlyMyDataStaysOpen() throws Exception {
        String user = newUser(true, true);
        post(user, "/me/consents/" + consentId(user, "Service use") + "/withdraw", null);
        for (String path : List.of("/contents", "/me/health", "/chat/sessions", "/game/modules", "/me/survey")) {
            assertThat(get(user, path).error()).as(path).isEqualTo("service_consent_required");
        }
        for (String path : List.of("/me", "/me/consents", "/me/export", "/me/requests")) {
            assertThat(get(user, path).status()).as(path).isEqualTo(200);
        }
    }

    @Test
    void nobodyCanWithdrawSomeoneElsesConsent() throws Exception {
        String amel = newUser(true, false);
        String other = newUser(true, false);
        assertThat(post(other, "/me/consents/" + consentId(amel, "Health data") + "/withdraw", null).status()).isEqualTo(404);
        assertThat(get(amel, "/me/health").status()).isEqualTo(200);
    }

    @Test
    void anOutdatedConsentTextIsRefused() throws Exception {
        String user = newUser(false, false);
        assertThat(post(user, "/me/consents", Map.of("consent_purpose", "Survey", "consent_version", "v0.9")).error())
                .isEqualTo("consent_text_changed");
    }

    @Test
    void csvExportNeutralisesSpreadsheetFormulas() throws Exception {
        String user = newUser(false, false);
        post(user, "/chat/messages", Map.of("text", "=HYPERLINK(\"http://example.test\")"));
        String csv = get(user, "/me/export?format=csv").text();
        assertThat(csv).startsWith("\uFEFFtable,row,field,value").contains("\"'=HYPERLINK(\"\"http://example.test\"\")\"");
    }

    @Test
    void deletingAnAccountErasesDataAndKeepsProofs() throws Exception {
        String user = newUser(true, true);
        UUID pid = pid(user);
        post(user, "/me/health/checkins", Map.of("checkin_date", "2026-01-01", "side_effects", List.of("Pain")));
        call(user, "PUT", "/me/health", Map.of("cancer_type", "Breast", "treatment_types", List.of("Surgery")));
        post(user, "/me/survey", Map.of("unmet_needs", List.of("Legal"), "support_sources", List.of("Family"), "chifaa_satisfaction", 4));
        UUID session = UUID.fromString(post(user, "/chat/messages", Map.of("text", "Je n'en peux plus")).body().get("session_id").asText());
        String consent = consentId(user, "Health data");
        String request = post(user, "/me/requests", Map.of("record_type", "Deletion request")).body().get("request_id").asText();
        assertThat(post(user, "/me/requests", Map.of("record_type", "Deletion request")).error()).isEqualTo("already_requested");

        String steward = staff("DS-01");
        assertThat(get(steward, "/staff/requests/" + request + "/identity?purpose=Curiosity").error()).isEqualTo("purpose_required");
        assertThat(get(steward, "/staff/requests/" + request + "/identity?purpose=Support").body().get("display_name").asText()).isEqualTo("Amel");
        assertThat(count("SELECT count(*) FROM access_log WHERE table_name = 'identities' AND record_ref = ?", request)).isEqualTo(1);
        assertThat(post(steward, "/staff/requests/" + request + "/delete-account", null).status()).isEqualTo(200);

        for (String table : List.of("users", "identities", "health_profiles", "health_profile_treatments", "health_checkins",
                "chat_sessions", "survey_responses")) {
            assertThat(count("SELECT count(*) FROM " + table + " WHERE user_pid = ?", pid)).as(table).isZero();
        }
        assertThat(count("SELECT count(*) FROM messages WHERE session_id = ?", session)).isZero();
        assertThat(count("SELECT count(*) FROM consents WHERE consent_id = ? AND user_pid IS NULL", consent)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM data_requests WHERE request_id = ? AND user_pid IS NULL AND closed_at IS NOT NULL", request)).isEqualTo(1);
        assertThat(get(user, "/me").status()).isEqualTo(401);
    }
}
