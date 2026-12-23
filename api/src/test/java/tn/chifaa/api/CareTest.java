package tn.chifaa.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** M3, M4, M5, M8, M9 and the matching back-office pages. */
class CareTest extends ApiTest {

    @Test
    void savesTheHealthProfileAndAcceptsNoAnswer() throws Exception {
        String user = newUser(true, false);
        var saved = call(user, "PUT", "/me/health", Map.of("cancer_type", "Breast", "diagnosis_year", 2024,
                "treatment_types", List.of("Surgery", "Chemotherapy"))).body();
        assertThat(saved.get("treatment_types")).hasSize(2);
        assertThat(saved.get("care_phase").isNull()).isTrue();
        call(user, "PUT", "/me/health", Map.of("treatment_types", List.of("Prefer not to say")));
        assertThat(get(user, "/me/health").body().get("treatment_types")).hasSize(1);
        assertThat(call(user, "PUT", "/me/health", Map.of("treatment_types", List.of("Prefer not to say", "Surgery"))).status()).isEqualTo(400);
        assertThat(call(user, "PUT", "/me/health", Map.of("diagnosis_year", LocalDate.now().getYear() + 1)).status()).isEqualTo(400);
    }

    @Test
    void refusesACheckinInTheFuture() throws Exception {
        String user = newUser(true, false);
        var body = Map.of("checkin_date", LocalDate.now().plusDays(2).toString(), "side_effects", List.of("Fatigue"));
        assertThat(post(user, "/me/health/checkins", body).status()).isEqualTo(400);
    }

    @Test
    void theLibraryHidesDraftsAndExpiredSheets() throws Exception {
        String visible = approvedSheet("Nutrition", "Visible zeste", "Texte");
        String expired = approvedSheet("Nutrition", "Expired zeste", "Texte");
        db.sql("UPDATE kb_items SET review_date = CURRENT_DATE - 10, expiry_date = CURRENT_DATE - 1 WHERE content_id = ?").param(expired).update();
        String draft = approvedSheet("Nutrition", "Draft zeste", "Texte");
        db.sql("UPDATE kb_items SET approval_status = 'Draft' WHERE content_id = ?").param(draft).update();

        String user = newUser(false, false);
        assertThat(get(user, "/contents?q=ZESTÉ").body().findValuesAsText("content_id")).containsExactly(visible);
        assertThat(get(user, "/contents/" + expired).status()).isEqualTo(404);
        assertThat(get(user, "/contents/" + draft).status()).isEqualTo(404);
    }

    @Test
    void theCompanionQuotesTheLibraryOrSaysItDoesNotKnow() throws Exception {
        String sheet = approvedSheet("Side effects", "La fatigue au quotidien", "Se reposer.");
        String user = newUser(false, false);
        var answer = post(user, "/chat/messages", Map.of("text", "Je ressens de la fatigue")).body();
        assertThat(answer.get("kind").asText()).isEqualTo("ANSWER");
        assertThat(answer.get("reply").get("content_id").asText()).isEqualTo(sheet);
        String session = answer.get("session_id").asText();

        var unknown = post(user, "/chat/messages", Map.of("session_id", session, "text", "Quelle est la capitale du Japon ?")).body();
        assertThat(unknown.get("kind").asText()).isEqualTo("NO_MATCH");
        assertThat(unknown.get("reply").get("content_id").isNull()).isTrue();
        post(user, "/chat/messages", Map.of("session_id", session, "text", "La capitale japonaise ?"));
        assertThat(count("SELECT count(*) FROM messages WHERE session_id = ?::uuid AND rephrase_flag", session)).isEqualTo(1);

        String reply = answer.get("reply").get("message_id").asText();
        assertThat(post(user, "/chat/messages/" + reply + "/feedback", Map.of("rating", 6)).status()).isEqualTo(400);
        assertThat(post(user, "/chat/messages/" + reply + "/feedback", Map.of("rating", 2)).status()).isEqualTo(200);
        var rated = get(staff("CR-01"), "/staff/answers");
        assertThat(rated.text()).contains("Je ressens de la fatigue").doesNotContain(pid(user).toString());
    }

    @Test
    void conversationsArePrivate() throws Exception {
        String amel = newUser(false, false);
        var exchange = post(amel, "/chat/messages", Map.of("text", "Bonjour")).body();
        String session = exchange.get("session_id").asText();
        String other = newUser(false, false);
        assertThat(get(other, "/chat/sessions/" + session).status()).isEqualTo(404);
        assertThat(post(other, "/chat/messages", Map.of("session_id", session, "text", "Bonjour")).status()).isEqualTo(404);
        String reply = exchange.get("reply").get("message_id").asText();
        assertThat(post(other, "/chat/messages/" + reply + "/feedback", Map.of("rating", 1)).status()).isEqualTo(404);
        assertThat(get(other, "/chat/sessions").body()).isEmpty();
    }

    @Test
    void distressCreatesASafetyEventThatIsFollowedUntilResolved() throws Exception {
        String user = newUser(false, false);
        var exchange = post(user, "/chat/messages", Map.of("text", "Je n'en peux plus")).body();
        assertThat(exchange.get("kind").asText()).isEqualTo("DISTRESS");
        assertThat(exchange.get("question").get("distress_flag").asBoolean()).isTrue();
        String event = db.sql("SELECT event_id::text FROM safety_events WHERE user_pid = ? AND event_status = 'Open' AND severity = 'Medium'")
                .param(pid(user)).query(String.class).single();

        String reviewer = staff("SR-01");
        String path = "/staff/safety-events/" + event;
        var resolve = Map.of("event_status", "Resolved", "action_taken", "Human contacted", "referral_outcome", "N/A");
        assertThat(call(reviewer, "PUT", path, resolve).error()).isEqualTo("action_required");
        assertThat(post(reviewer, path + "/assign", Map.of("reviewer_id", "CT-01")).status()).isEqualTo(400);
        assertThat(post(reviewer, path + "/assign", Map.of("reviewer_id", "SR-01")).body().get("event_status").asText()).isEqualTo("In progress");
        assertThat(get(reviewer, path + "/messages").body()).hasSize(1);
        assertThat(count("SELECT count(*) FROM access_log WHERE table_name = 'messages' AND record_ref = ?", event)).isEqualTo(1);
        assertThat(call(reviewer, "PUT", path, resolve).body().get("resolution_hours").isNumber()).isTrue();
        assertThat(call(reviewer, "PUT", path, Map.of("event_status", "In progress")).body().get("resolved_at").isNull()).isTrue();
    }

    @Test
    void theQueueShowsTheMostSeriousEventsFirst() throws Exception {
        for (String severity : List.of("Low", "Critical", "Medium", "High")) {
            db.sql("INSERT INTO safety_events (trigger_type, severity, flagged_at) VALUES ('Staff report', ?, now())").param(severity).update();
        }
        List<String> open = new java.util.ArrayList<>();
        get(staff("SR-01"), "/staff/safety-events").body().forEach(e -> {
            if (e.get("event_status").asText().equals("Open")) {
                open.add(e.get("severity").asText());
            }
        });
        List<String> order = List.of("Critical", "High", "Medium", "Low");
        assertThat(open).isSortedAccordingTo(java.util.Comparator.comparingInt(order::indexOf)).contains("Critical", "Low");
    }

    @Test
    void anApprovedSheetIsReplacedOnlyWhenItsNewVersionIsApproved() throws Exception {
        String writer = staff("CT-01");
        String clinician = staff("CR-01");
        var approval = Map.of("expiry_date", LocalDate.now().plusYears(1).toString(), "evidence_level", "Low", "local_applicability", "Applies");
        String first = post(writer, "/staff/contents", sheet("Version un")).body().get("content_id").asText();
        String user = newUser(false, false);
        assertThat(get(user, "/contents/" + first).status()).isEqualTo(404);
        assertThat(post(clinician, "/staff/contents/" + first + "/approve", approval).status()).isEqualTo(200);
        assertThat(get(user, "/contents/" + first).status()).isEqualTo(200);

        var next = call(writer, "PUT", "/staff/contents/" + first, sheet("Version deux")).body();
        String second = next.get("content_id").asText();
        assertThat(second).isNotEqualTo(first);
        assertThat(next.get("content_version").asText()).isEqualTo("v1.1");
        assertThat(get(user, "/contents/" + first).status()).isEqualTo(200);
        assertThat(call(writer, "PUT", "/staff/contents/" + first, sheet("Version trois")).status()).isEqualTo(409);

        post(clinician, "/staff/contents/" + second + "/approve", approval);
        assertThat(get(user, "/contents/" + first).status()).isEqualTo(404);
        assertThat(get(user, "/contents/" + second).status()).isEqualTo(200);
        assertThat(post(clinician, "/staff/contents/" + second + "/approve", approval).status()).isEqualTo(409);
    }

    private static Map<String, Object> sheet(String title) {
        return Map.of("title", title, "topic", "Exams", "content_text", "Texte", "language", "French",
                "source_type", "Expert consensus", "source_reference", "Test");
    }

    @Test
    void theDirectoryFlagsServicesNotCheckedForAYear() throws Exception {
        String writer = staff("CT-01");
        var body = Map.of("org_name", "Service test", "service_type", "Legal", "governorate", "TN-31", "cost", "Free",
                "verification_method", "Phone call", "service_languages", List.of("Darija", "French"));
        assertThat(post(writer, "/staff/organisations", body).status()).isEqualTo(201);
        db.sql("UPDATE organisations SET verified_date = CURRENT_DATE - 400 WHERE org_name = 'Service test'").update();
        var stale = get(writer, "/staff/organisations").body().get(0);
        assertThat(stale.get("needs_check").asBoolean()).isTrue();
        post(writer, "/staff/organisations/" + stale.get("org_id").asText() + "/verify", Map.of("verification_method", "Site visit"));
        assertThat(get(writer, "/staff/organisations").body().get(0).get("needs_check").asBoolean()).isFalse();
        assertThat(get(null, "/organisations?governorate=TN-31&service_type=Legal").text()).contains("Service test");
        assertThat(get(null, "/organisations?serviceType=Oncology").text()).doesNotContain("Service test");
    }

    @Test
    void theGameScoresOnTheServerAndExplainsMistakes() throws Exception {
        String user = newUser(false, false);
        assertThat(get(user, "/game/modules/GM-01").text()).doesNotContain("correct", "explanation");
        var started = post(user, "/game/modules/GM-01/attempts", Map.of("choices", List.of(0, 1, 0, 0))).body();
        assertThat(started.get("pre_score").asInt()).isZero();
        String finish = "/game/attempts/" + started.get("attempt_id").asText() + "/finish";
        assertThat(post(newUser(false, false), finish, Map.of("choices", List.of(1, 0, 2, 1))).status()).isEqualTo(404);
        var result = post(user, finish, Map.of("choices", List.of(1, 0, 2, 0))).body();
        assertThat(result.get("quiz_score").asInt()).isEqualTo(75);
        assertThat(result.get("corrections").get(3).get("right").asBoolean()).isFalse();
        assertThat(post(user, finish, Map.of("choices", List.of(1, 0, 2, 1))).status()).isEqualTo(404);
        assertThat(post(user, "/game/modules/GM-01/attempts", Map.of("choices", List.of(9, 0, 0, 0))).status()).isEqualTo(400);
    }

    @Test
    void theSurveyIsAnsweredOncePerWave() throws Exception {
        String user = newUser(false, true);
        var body = Map.of("unmet_needs", List.of("Legal", "Financial"), "support_sources", List.of("Family"),
                "chifaa_satisfaction", 5, "open_comments", "Merci");
        assertThat(get(user, "/me/survey").body().get("answered").asBoolean()).isFalse();
        assertThat(post(user, "/me/survey", body).status()).isEqualTo(201);
        assertThat(post(user, "/me/survey", body).error()).isEqualTo("already_answered");
    }

    @Test
    void theDashboardHidesGroupsUnderFivePeople() throws Exception {
        approvedSheet("Fertility", "Fertilité", "Texte");
        for (int i = 0; i < 4; i++) {
            post(newUser(false, false), "/chat/messages", Map.of("text", "fertilité"));
        }
        assertThat(figure("Fertility").isNull()).isTrue();
        // The same person asking again does not make the group bigger.
        String fifth = newUser(false, false);
        post(fifth, "/chat/messages", Map.of("text", "fertilité"));
        assertThat(figure("Fertility").asInt()).isEqualTo(5);
    }

    private com.fasterxml.jackson.databind.JsonNode figure(String topic) throws Exception {
        for (var f : get(staff("AD-01"), "/staff/dashboard").body().get("topics")) {
            if (f.get("label").asText().equals(topic)) {
                return f.get("value");
            }
        }
        throw new AssertionError("Topic missing: " + topic);
    }
}
