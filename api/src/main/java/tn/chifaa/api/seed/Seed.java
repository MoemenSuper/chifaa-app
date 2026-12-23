package tn.chifaa.api.seed;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tn.chifaa.api.ContentController.Content;
import tn.chifaa.api.Settings;
import tn.chifaa.api.companion.Companion;
import tn.chifaa.api.companion.Text;
import tn.chifaa.api.security.PhoneVault;
import tn.chifaa.api.staff.StaffAccountController;

/**
 * Fictional dataset (section 7 of the spec): 200 users, 50+ sheets, 30 services, 500 messages.
 * Run with: ./gradlew seed. The random generator has a fixed seed, so every run gives the same data;
 * only the dates move, because they are counted back from today.
 */
@Component
public class Seed implements ApplicationRunner {
    private static final int USERS = 200;
    private static final int SERVICES = 30;
    private static final int QUESTIONS = 250; // each one has an answer: 500 messages

    private static final List<String> NAMES = List.of("Amel", "Salma", "Ines", "Rim", "Nadia", "Hela", "Mouna", "Sonia",
            "Leila", "Olfa", "Emna", "Wafa", "Samia", "Yosra", "Dorra", "Asma", "Hajer", "Latifa", "Zohra", "Fatma");
    private static final List<String> AGES = List.of("18–29", "30–39", "40–49", "40–49", "50–59", "50–59", "60+");
    private static final List<String> GOVERNORATES = List.of("TN-11", "TN-12", "TN-13", "TN-14", "TN-21", "TN-22",
            "TN-23", "TN-31", "TN-32", "TN-33", "TN-34", "TN-41", "TN-42", "TN-43", "TN-51", "TN-52", "TN-53", "TN-61",
            "TN-71", "TN-72", "TN-73", "TN-81", "TN-82", "TN-83");
    private static final List<String> LANGUAGES = List.of("French", "French", "Darija", "Darija", "MSA", "Mixed");
    private static final List<String> PHASES = List.of("Newly diagnosed", "Awaiting treatment", "In active treatment",
            "In active treatment", "Post-treatment follow-up", "Remission", "Recurrence", "Prefer not to say");
    private static final List<String> PERIODS = List.of("<1 yr", "1–2 yrs", "3–5 yrs", ">5 yrs");
    private static final List<String> TREATMENTS = List.of("Surgery", "Reconstruction", "Chemotherapy", "Radiotherapy",
            "Hormone therapy", "Targeted therapy", "Immunotherapy");
    private static final List<String> EFFECTS = List.of("Fatigue", "Nausea", "Hair loss", "Pain", "Arm swelling",
            "Hot flushes", "Skin changes", "Sleep problems", "Low mood", "Tingling", "Other");
    private static final List<String> NEEDS = List.of("Information", "Emotional", "Financial", "Legal", "Fertility",
            "Practical", "Other");
    private static final List<String> SOURCES = List.of("Family", "Peers", "Association", "Clinician", "Online", "CHIFAA");
    private static final List<String> SERVICE_TYPES = List.of("Oncology", "Psychological", "Legal", "Fertility",
            "Financial", "Peer support", "Prosthesis and wigs", "Transport", "CNAM assistance");
    private static final List<String> SERVICE_NAMES = List.of("Centre d’oncologie", "Espace d’écoute", "Permanence juridique",
            "Consultation fertilité", "Fonds de solidarité", "Cercle de paroles", "Atelier prothèses et perruques",
            "Navette vers l’hôpital", "Guichet d’aide CNAM");
    private static final List<String> SERVICE_PLACES = List.of("El Yasmine", "El Ward", "Ennour", "Ezzitouna", "El Bahr",
            "Errabii", "El Margoum", "Essafsaf");
    private static final List<String> ASKED = List.of("Comment gérer la fatigue ?", "Je dors mal en ce moment",
            "Mes cheveux tombent, que faire ?", "Comment en parler à mes enfants ?", "Je n'ai plus d'appétit",
            "Quels papiers pour la CNAM ?", "Je veux reprendre le travail", "Est-ce que je peux faire du sport ?",
            "J'ai peur de l'examen", "Comment me préparer à une mammographie ?", "Je voudrais parler de fertilité",
            "Quelle dose dois-je prendre ?", "Quel temps fera-t-il demain ?", "Où trouver une perruque ?",
            "كيف أنام بشكل أفضل؟", "أشعر بالتعب كل يوم", "ما هي الوثائق المطلوبة للكنام؟", "أنا خائفة من النتيجة",
            "كيف أتحدث مع أطفالي؟", "كم حبة يجب أن أتناول؟", "ما عاصمة اليابان؟",
            "شنوة نعمل للتعب؟", "شعري بدا يطيح", "ما عنديش شهية ناكل", "كيفاش نحكي مع صغاري؟", "نحب نرجع للخدمة",
            "شنوة الوراق متاع الكنام؟", "kifech norked mli7", "nheb na3ref 3la cnam", "chnowa na3mel lel ta3eb",
            "Je n'en peux plus", "ما عادش نجم", "ma 3adech najjem");

    private final Random random = new Random(2026);
    private final LocalDate today = LocalDate.now();
    private final JdbcTemplate template;
    private final JdbcClient db;
    private final TransactionTemplate transaction;
    private final PhoneVault vault;
    private final Companion companion;
    private final Settings settings;
    private final ObjectMapper json;

    Seed(JdbcTemplate template, JdbcClient db, TransactionTemplate transaction, PhoneVault vault, Companion companion,
         Settings settings, ObjectMapper json) {
        this.template = template;
        this.db = db;
        this.transaction = transaction;
        this.vault = vault;
        this.companion = companion;
        this.settings = settings;
        this.json = json;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!args.containsOption("seed")) {
            return;
        }
        if (settings.demoStaffPassword() == null || settings.demoStaffPassword().isBlank()) {
            throw new IllegalStateException("DEMO_STAFF_PASSWORD is missing from .env");
        }
        Schema.recreate(template);
        List<JsonNode> sheets = json.readValue(new ClassPathResource("seed/sheets.json").getInputStream(), new TypeReference<>() {
        });
        transaction.executeWithoutResult(status -> {
            staff();
            sheets(sheets);
            services();
            List<UUID> users = users();
            conversations(users);
            gameAndSurvey(users);
            requests(users);
        });
        for (String table : List.of("users", "kb_items", "organisations", "messages", "safety_events", "health_checkins")) {
            System.out.printf("%-16s %d%n", table, db.sql("SELECT count(*) FROM " + table).query(Long.class).single());
        }
    }

    private void staff() {
        String hash = StaffAccountController.PASSWORDS.encode(settings.demoStaffPassword());
        String[][] accounts = {{"DS-01", "donnees", "Data steward"}, {"CR-01", "clinique", "Clinical reviewer"},
                {"CR-02", "clinique2", "Clinical reviewer"}, {"SR-01", "securite", "Safety reviewer"},
                {"SR-02", "securite2", "Safety reviewer"}, {"CT-01", "contenu", "Content team"}, {"AD-01", "admin", "Admin"}};
        for (String[] a : accounts) {
            db.sql("INSERT INTO staff (staff_id, login, role, password_hash) VALUES (?, ?, ?, ?)")
                    .params(a[0], a[1], a[2], hash).update();
        }
    }

    private void sheets(List<JsonNode> sheets) {
        for (JsonNode sheet : sheets) {
            for (String language : List.of("French", "MSA", "Darija")) {
                if (sheet.has(language)) {
                    sheet(sheet.get("topic").asText(), language, sheet.get(language).get(0).asText(),
                            sheet.get(language).get(1).asText(), "Clinically approved", today.minusDays(10 + random.nextInt(200)), 365);
                }
            }
        }
        // One of each case the reviewers must handle: drafts, expired sheets, a retired one.
        String text = "Texte de démonstration en attente de relecture.\n\nCe contenu est fictif.";
        sheet("Daily life", "French", "Voyager entre deux rendez-vous", text, "Draft", null, 0);
        sheet("Nutrition", "French", "Le ramadan et la maladie", text, "Draft", null, 0);
        sheet("Body image", "MSA", "اختيار وشاح مريح", "نص تجريبي في انتظار المراجعة.\n\nهذا المحتوى خيالي.", "Draft", null, 0);
        sheet("Exams", "French", "Ancienne fiche sur les délais", text, "Clinically approved", today.minusDays(500), 365);
        sheet("Treatments", "French", "Ancienne fiche sur les séances", text, "Clinically approved", today.minusDays(400), 365);
        sheet("Rights and aid", "French", "Ancien formulaire", text, "Retired", today.minusDays(300), 365);
    }

    private void sheet(String topic, String language, String title, String text, String status, LocalDate reviewed, int days) {
        boolean draft = reviewed == null;
        db.sql("""
                INSERT INTO kb_items (topic, language, title, content_text, approval_status, review_date, expiry_date,
                    clinical_reviewer, evidence_level, local_applicability, source_type, source_reference, content_version)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'Expert consensus', 'Source fictive, projet étudiant CHIFAA', 'v1.0')""")
                .params(topic, language, title, text, status, reviewed, draft ? null : reviewed.plusDays(days),
                        draft ? null : pick(List.of("CR-01", "CR-02")), draft ? null : "Expert opinion",
                        draft ? null : "Applies").update();
    }

    /** Phone numbers start with 00: no Tunisian line does, so the call button can never reach a real person. */
    private void services() {
        for (int i = 0; i < SERVICES; i++) {
            int type = i % SERVICE_TYPES.size();
            String id = db.sql("""
                            INSERT INTO organisations (org_name, service_type, governorate, contact_phone, address, cost,
                                                       verified_date, verification_method)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING org_id""")
                    .params(SERVICE_NAMES.get(type) + " " + SERVICE_PLACES.get(i % SERVICE_PLACES.size()) + " (fictif)",
                            SERVICE_TYPES.get(type), GOVERNORATES.get((i * 7) % GOVERNORATES.size()),
                            "+216 00 100 %03d".formatted(i + 1), (i + 3) + ", rue de l’Exemple",
                            pick(List.of("Free", "Free", "Covered by CNAM", "Paid", "Unknown")),
                            today.minusDays(i % 6 == 5 ? 380 + i : 10 + random.nextInt(300)),
                            pick(List.of("Phone call", "Site visit", "Partner confirmation")))
                    .query(String.class).single();
            for (String language : some(List.of("Darija", "French", "MSA"), 1, 3)) {
                db.sql("INSERT INTO organisation_languages VALUES (?, ?)").params(id, language).update();
            }
        }
    }

    private List<UUID> users() {
        List<UUID> users = new ArrayList<>();
        for (int i = 1; i <= USERS; i++) {
            UUID pid = new UUID(random.nextLong(), random.nextLong());
            LocalDate registered = today.minusDays(5 + random.nextInt(300));
            String phone = "+21600%06d".formatted(i);
            db.sql("""
                    INSERT INTO users (user_pid, age_band, governorate, preferred_language, access_channel,
                                       age_confirmed_18plus, registration_date, last_active_date)
                    VALUES (?, ?, ?, ?, 'App', TRUE, ?, ?)""")
                    .params(pid, pick(AGES), pick(GOVERNORATES), pick(LANGUAGES), registered,
                            registered.plusDays(random.nextInt((int) (today.toEpochDay() - registered.toEpochDay()) + 1)))
                    .update();
            db.sql("INSERT INTO identities (user_pid, phone_number_enc, phone_hash, display_name_enc) VALUES (?, ?, ?, ?)")
                    .params(pid, vault.encrypt(phone), vault.hash(phone), chance(70) ? vault.encrypt(pick(NAMES)) : null).update();
            consent(pid, "Service use", registered, false);
            // The first account always has every consent: it is the one used for demonstrations.
            if (i == 1 || chance(70)) {
                boolean withdrawn = i != 1 && chance(8);
                consent(pid, "Health data", registered, withdrawn);
                health(pid, registered);
            }
            if (i == 1 || chance(50)) {
                consent(pid, "Survey", registered, false);
            }
            users.add(pid);
        }
        return users;
    }

    private void consent(UUID pid, String purpose, LocalDate given, boolean withdrawn) {
        db.sql("""
                INSERT INTO consents (user_pid, consent_purpose, consent_version, consent_status, given_at, withdrawn_at, capture_method)
                VALUES (?, ?, ?, ?, ?, ?, 'In-app')""")
                .params(pid, purpose, settings.consentVersion(), withdrawn ? "Withdrawn" : "Given", at(given),
                        withdrawn ? at(given.plusDays(3)) : null).update();
    }

    private void health(UUID pid, LocalDate registered) {
        int period = random.nextInt(PERIODS.size());
        int yearsAgo = List.of(0, 1, 4, 7).get(period);
        db.sql("""
                INSERT INTO health_profiles (user_pid, cancer_type, care_phase, diagnosis_period_band, diagnosis_year,
                                             facility_type, fertility_info_interest, health_consent_version)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(pid, pick(List.of("Breast", "Breast", "Breast", "Breast", "Other", "Prefer not to say")), pick(PHASES),
                        PERIODS.get(period), today.getYear() - yearsAgo,
                        pick(List.of("Public hospital", "Public hospital", "Private clinic", "Abroad", "Prefer not to say")),
                        chance(30), settings.consentVersion()).update();
        for (String treatment : some(TREATMENTS, 0, 3)) {
            db.sql("INSERT INTO health_profile_treatments VALUES (?, ?)").params(pid, treatment).update();
        }
        int count = 2 + random.nextInt(5);
        for (int i = 0; i < count; i++) {
            LocalDate date = today.minusDays(7L * i + 1);
            if (date.isBefore(registered)) {
                break;
            }
            UUID id = db.sql("INSERT INTO health_checkins (user_pid, checkin_date) VALUES (?, ?) RETURNING checkin_id")
                    .params(pid, date).query(UUID.class).single();
            for (String effect : some(EFFECTS, 0, 5)) {
                db.sql("INSERT INTO checkin_side_effects VALUES (?, ?)").params(id, effect).update();
            }
        }
    }

    /** Real answers from the real companion, so the demonstration data cannot contradict the code. */
    private void conversations(List<UUID> users) {
        List<Content> library = db.sql("SELECT * FROM visible_kb_items").query(Content.class).list();
        String version = "KB-" + today.format(DateTimeFormatter.BASIC_ISO_DATE);
        int asked = 0;
        while (asked < QUESTIONS) {
            UUID pid = pick(users);
            OffsetDateTime time = at(today.minusDays(random.nextInt(60)));
            int length = Math.min(1 + random.nextInt(3), QUESTIONS - asked);
            UUID session = db.sql("""
                            INSERT INTO chat_sessions (user_pid, channel, started_at, ended_at)
                            VALUES (?, 'App', ?, ?) RETURNING session_id""")
                    .params(pid, time, time.plusMinutes(3L * length)).query(UUID.class).single();
            for (int i = 0; i < length; i++, asked++) {
                String question = pick(ASKED);
                Companion.Answer answer = companion.answer(question, "French", library);
                boolean distress = answer.kind() == Companion.Kind.DISTRESS;
                OffsetDateTime askedAt = time.plusMinutes(3L * i);
                db.sql("""
                        INSERT INTO messages (session_id, sender_role, message_timestamp, message_text, detected_language,
                                              topic_tag, distress_flag) VALUES (?, 'User', ?, ?, ?, ?, ?)""")
                        .params(session, askedAt, question, Text.detectLanguage(question), answer.topic(), distress).update();
                db.sql("""
                        INSERT INTO messages (session_id, sender_role, message_timestamp, message_text, detected_language,
                                              topic_tag, content_id, response_latency_ms, kb_version, user_feedback)
                        VALUES (?, 'AI', ?, ?, ?, ?, ?, ?, ?, ?)""")
                        .params(session, askedAt.plusSeconds(1), answer.text(), answer.language(), answer.topic(),
                                answer.content() == null ? null : answer.content().contentId(), 5 + random.nextInt(60), version,
                                chance(50) ? pick(List.of(1, 2, 3, 4, 4, 5, 5)) : null).update();
                if (distress) {
                    safetyEvent(pid, session, answer, askedAt);
                }
            }
        }
    }

    private void safetyEvent(UUID pid, UUID session, Companion.Answer answer, OffsetDateTime flagged) {
        String status = pick(List.of("Open", "Open", "In progress", "Resolved", "Resolved", "Closed"));
        boolean finished = status.equals("Resolved") || status.equals("Closed");
        db.sql("""
                INSERT INTO safety_events (user_pid, session_id, reviewer_id, trigger_type, severity, action_taken,
                                           event_status, flagged_at, resolved_at, referral_outcome)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(pid, session, status.equals("Open") ? null : pick(List.of("SR-01", "SR-02")), answer.trigger(),
                        answer.severity(), finished ? pick(List.of("Resource shared", "Human contacted")) : null, status, flagged,
                        finished ? flagged.plusMinutes(20 + random.nextInt(600)) : null, finished ? "N/A" : null).update();
    }

    private void gameAndSurvey(List<UUID> users) {
        String[][] modules = {{"GM-01", "Préparer un rendez-vous médical", "Daily life"},
                {"GM-02", "Trier le vrai du faux en ligne", "Daily life"}, {"GM-03", "Mes données, mes droits", "Rights and aid"}};
        for (String[] m : modules) {
            db.sql("INSERT INTO game_modules (module_id, title, topic) VALUES (?, ?, ?)").params(m[0], m[1], m[2]).update();
        }
        for (UUID pid : users.subList(1, users.size())) {
            if (chance(35)) {
                int before = 25 * random.nextInt(4);
                db.sql("""
                        INSERT INTO game_attempts (user_pid, module_id, attempt_number, pre_score, quiz_score, completion_status, completed_at)
                        VALUES (?, ?, 1, ?, ?, 'Completed', ?)""")
                        .params(pid, pick(List.of("GM-01", "GM-02", "GM-03")), before, Math.min(100, before + 25 * random.nextInt(3)),
                                at(today.minusDays(random.nextInt(40)))).update();
            }
            List<String> consent = db.sql("SELECT consent_id FROM consents WHERE user_pid = ? AND consent_purpose = 'Survey'")
                    .param(pid).query(String.class).list();
            if (!consent.isEmpty() && chance(50)) {
                UUID id = db.sql("""
                                INSERT INTO survey_responses (user_pid, consent_id, survey_wave, survey_date, chifaa_satisfaction)
                                VALUES (?, ?, ?, ?, ?) RETURNING response_id""")
                        .params(pid, consent.get(0), settings.surveyWave(), today.minusDays(random.nextInt(30)),
                                pick(List.of(2, 3, 4, 4, 5, 5))).query(UUID.class).single();
                some(NEEDS, 1, 3).forEach(n -> db.sql("INSERT INTO survey_unmet_needs VALUES (?, ?)").params(id, n).update());
                some(SOURCES, 1, 3).forEach(s -> db.sql("INSERT INTO survey_support_sources VALUES (?, ?)").params(id, s).update());
            }
        }
    }

    private void requests(List<UUID> users) {
        List<String> types = List.of("Deletion request", "Access request", "Rectification");
        for (int i = 0; i < 8; i++) {
            LocalDate received = today.minusDays(2L + i * 3);
            boolean closed = i >= 4;
            db.sql("INSERT INTO data_requests (user_pid, handled_by, record_type, received_at, closed_at, outcome) VALUES (?, ?, ?, ?, ?, ?)")
                    .params(users.get(20 + i), closed ? "DS-01" : null, types.get(i % types.size()), received,
                            closed ? received.plusDays(2) : null, closed ? "Traitée (exemple)" : null).update();
        }
    }

    private boolean chance(int percent) {
        return random.nextInt(100) < percent;
    }

    private <T> T pick(List<T> list) {
        return list.get(random.nextInt(list.size()));
    }

    private <T> List<T> some(List<T> list, int min, int max) {
        List<T> copy = new ArrayList<>(list);
        java.util.Collections.shuffle(copy, random);
        return copy.subList(0, min + random.nextInt(max - min + 1));
    }

    private static OffsetDateTime at(LocalDate date) {
        return date.atTime(9, 30).atOffset(ZoneOffset.UTC);
    }
}
