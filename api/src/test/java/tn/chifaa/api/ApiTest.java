package tn.chifaa.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import tn.chifaa.api.security.Tokens;
import tn.chifaa.api.seed.Schema;

/** Common base: a real PostgreSQL database named chifaa_test, rebuilt at each run, and small helpers. */
@SpringBootTest(properties = "chifaa.simulate-sms=true")
@AutoConfigureMockMvc
@ContextConfiguration(initializers = ApiTest.TestDatabase.class)
abstract class ApiTest {
    private static final AtomicInteger PHONES = new AtomicInteger();

    @Autowired MockMvc http;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient db;
    @Autowired Tokens tokens;

    static class TestDatabase implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            String url = context.getEnvironment().getRequiredProperty("spring.datasource.url");
            String password = context.getEnvironment().getRequiredProperty("spring.datasource.password");
            String testUrl = url.replaceFirst("/[^/]+$", "/chifaa_test");
            try {
                try (Connection c = DriverManager.getConnection(url, "chifaa", password);
                     var exists = c.createStatement().executeQuery("SELECT 1 FROM pg_database WHERE datname = 'chifaa_test'")) {
                    if (!exists.next()) {
                        c.createStatement().execute("CREATE DATABASE chifaa_test");
                    }
                }
                JdbcTemplate template = new JdbcTemplate(new DriverManagerDataSource(testUrl, "chifaa", password));
                Schema.recreate(template);
                for (String[] s : new String[][] {{"DS-01", "Data steward"}, {"CR-01", "Clinical reviewer"},
                        {"SR-01", "Safety reviewer"}, {"CT-01", "Content team"}, {"AD-01", "Admin"}}) {
                    template.update("INSERT INTO staff (staff_id, login, role, password_hash) VALUES (?, ?, ?, 'x')", s[0], s[0], s[1]);
                }
                template.update("INSERT INTO game_modules VALUES ('GM-01', 'Test', 'Daily life')");
            } catch (Exception e) {
                throw new IllegalStateException("Is the database running? docker compose up -d", e);
            }
            TestPropertyValues.of("spring.datasource.url=" + testUrl).applyTo(context);
        }
    }

    record Reply(int status, String text, JsonNode body) {
        String error() {
            return body.path("error").asText();
        }
    }

    Reply call(String token, String method, String path, Object body) throws Exception {
        var request = request(HttpMethod.valueOf(method), path);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        }
        MockHttpServletResponse response = http.perform(request).andReturn().getResponse();
        String text = response.getContentAsString(StandardCharsets.UTF_8);
        JsonNode tree = text.startsWith("{") || text.startsWith("[") ? json.readTree(text) : json.nullNode();
        return new Reply(response.getStatus(), text, tree);
    }

    Reply get(String token, String path) throws Exception {
        return call(token, "GET", path, null);
    }

    Reply post(String token, String path, Object body) throws Exception {
        return call(token, "POST", path, body);
    }

    static String newPhone() {
        return "00%06d".formatted(PHONES.incrementAndGet());
    }

    String signupToken(String phone) throws Exception {
        String code = post(null, "/auth/code", Map.of("phone", phone)).body().get("code").asText();
        return post(null, "/auth/verify", Map.of("phone", phone, "code", code)).body().get("signup_token").asText();
    }

    static Map<String, Object> registration(String signupToken, boolean adult, boolean service, boolean health, boolean survey) {
        return Map.of("signup_token", signupToken, "age_confirmed", adult, "age_band", "40–49", "governorate", "TN-31",
                "preferred_language", "French", "display_name", "Amel", "consent_version", "v1.0",
                "service_consent", service, "health_consent", health, "survey_consent", survey);
    }

    /** Creates an account through the real sign-up and returns its token. */
    String newUser(boolean health, boolean survey) throws Exception {
        return post(null, "/auth/register", registration(signupToken(newPhone()), true, true, health, survey))
                .body().get("token").asText();
    }

    UUID pid(String token) {
        return UUID.fromString(tokens.read(token, Tokens.USER));
    }

    String staff(String id) {
        return tokens.create(Tokens.STAFF, id);
    }

    String consentId(String token, String purpose) throws Exception {
        for (JsonNode consent : get(token, "/me/consents").body()) {
            if (consent.get("consent_purpose").asText().equals(purpose) && consent.get("consent_status").asText().equals("Given")) {
                return consent.get("consent_id").asText();
            }
        }
        throw new AssertionError("No active consent: " + purpose);
    }

    int count(String sql, Object... params) {
        return db.sql(sql).params(params).query(Integer.class).single();
    }

    /** An approved sheet that the companion and the library can use. */
    String approvedSheet(String topic, String title, String text) {
        return db.sql("""
                        INSERT INTO kb_items (title, topic, content_text, language, source_type, source_reference, content_version,
                            approval_status, review_date, expiry_date, clinical_reviewer)
                        VALUES (?, ?, ?, 'French', 'Expert consensus', 'Test', 'v1.0', 'Clinically approved', CURRENT_DATE,
                                CURRENT_DATE + 30, 'CR-01') RETURNING content_id""")
                .params(title, topic, text).query(String.class).single();
    }
}
