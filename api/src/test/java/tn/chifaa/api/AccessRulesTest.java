package tn.chifaa.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tn.chifaa.api.security.Access;
import tn.chifaa.api.security.AccessInterceptor;
import tn.chifaa.api.security.Tokens;

class AccessRulesTest extends ApiTest {
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping endpoints;

    @Test
    void everyEndpointDeclaresExactlyOneAccessRule() {
        assertThat(endpoints.getHandlerMethods()).isNotEmpty();
        endpoints.getHandlerMethods().forEach((path, method) -> {
            if (AccessInterceptor.isOurs(method)) {
                long rules = Stream.of(Access.Public.class, Access.User.class, Access.Staff.class)
                        .filter(method::hasMethodAnnotation).count();
                assertThat(rules).as(path.toString()).isEqualTo(1);
            }
        });
    }

    @Test
    void onlyTheExpectedEndpointsArePublic() {
        Set<String> open = new java.util.TreeSet<>();
        endpoints.getHandlerMethods().forEach((path, method) -> {
            if (method.hasMethodAnnotation(Access.Public.class)) {
                open.addAll(path.getPatternValues());
            }
        });
        assertThat(open).containsExactlyInAnyOrder("/auth/code", "/auth/verify", "/auth/register", "/help-resources",
                "/organisations", "/staff/login", "/staff/login/code");
    }

    /** Even if a script were slipped into a text, the browser would refuse to run it. */
    @Test
    void theBackOfficeOnlyRunsItsOwnScripts() throws Exception {
        http.perform(MockMvcRequestBuilders.get("/backoffice/")).andExpect(status().isOk())
                .andExpect(forwardedUrl("/backoffice/index.html"))
                .andExpect(header().string("Content-Security-Policy", startsWith("default-src 'self'")));
        http.perform(MockMvcRequestBuilders.get("/backoffice/app.js")).andExpect(status().isOk());
    }

    /** Section 2 of the spec: each role sees only what it needs. */
    @ParameterizedTest
    @CsvSource({
            "/staff/contents,      CT-01 CR-01",
            "/staff/answers,       CR-01",
            "/staff/safety-events, SR-01",
            "/staff/organisations, CT-01 SR-01",
            "/staff/requests,      DS-01",
            "/staff/consents,      DS-01",
            "/staff/access-log,    DS-01 AD-01",
            "/staff/accounts,      AD-01",
            "/staff/dashboard,     DS-01 CR-01 SR-01 CT-01 AD-01"})
    void eachRoleSeesOnlyItsOwnPages(String path, String allowed) throws Exception {
        for (String id : List.of("DS-01", "CR-01", "SR-01", "CT-01", "AD-01")) {
            int expected = List.of(allowed.split(" ")).contains(id) ? 200 : 403;
            assertThat(get(staff(id), path).status()).as(id + " on " + path).isEqualTo(expected);
        }
    }

    @Test
    void writingNeedsTheRightRoleToo() throws Exception {
        Map<String, Object> approval = Map.of("expiry_date", "2099-01-01", "evidence_level", "High", "local_applicability", "Applies");
        assertThat(post(staff("CT-01"), "/staff/contents/KB-0001/approve", approval).status()).isEqualTo(403);
        assertThat(post(staff("CR-01"), "/staff/contents", Map.of()).status()).isEqualTo(403);
        assertThat(post(staff("AD-01"), "/staff/requests/REQ-001/delete-account", null).status()).isEqualTo(403);
    }

    @Test
    void tokensAreCheckedAndCannotBeSwapped() throws Exception {
        String user = newUser(true, true);
        assertThat(get(null, "/me").status()).isEqualTo(401);
        assertThat(get("not-a-token", "/me").status()).isEqualTo(401);
        assertThat(get(user, "/staff/dashboard").status()).isEqualTo(401);
        assertThat(get(staff("DS-01"), "/me").status()).isEqualTo(401);
        assertThat(get(tokens.create(Tokens.SECOND_FACTOR, "AD-01"), "/staff/accounts").status()).isEqualTo(401);
    }

    @Test
    void aDisabledStaffAccountStopsWorkingAtOnce() throws Exception {
        db.sql("INSERT INTO staff (staff_id, login, role, password_hash) VALUES ('CT-09', 'ct9', 'Content team', 'x')").update();
        assertThat(get(staff("CT-09"), "/staff/contents").status()).isEqualTo(200);
        assertThat(post(staff("AD-01"), "/staff/accounts/CT-09/deactivate", null).status()).isEqualTo(200);
        assertThat(get(staff("CT-09"), "/staff/contents").status()).isEqualTo(401);
        assertThat(post(staff("AD-01"), "/staff/accounts/AD-01/deactivate", null).status()).isEqualTo(409);
    }

    @Test
    void staffLoginNeedsThePasswordThenTheCode() throws Exception {
        Map<String, Object> account = Map.of("staff_id", "SR-08", "login", "sr8", "password", "a long test password", "role", "Safety reviewer");
        assertThat(post(staff("AD-01"), "/staff/accounts", account).status()).isEqualTo(201);
        assertThat(count("SELECT count(*) FROM staff WHERE password_hash LIKE '%long test%'")).isZero();

        var login = post(null, "/staff/login", Map.of("login", "sr8", "password", "a long test password"));
        assertThat(login.body().get("token").isNull()).isTrue();
        String ticket = login.body().get("ticket").asText();
        var done = post(null, "/staff/login/code", Map.of("ticket", ticket, "code", login.body().get("code").asText()));
        assertThat(get(done.body().get("token").asText(), "/staff/me").body().get("role").asText()).isEqualTo("Safety reviewer");
    }

    @Test
    void passwordGuessingIsBlocked() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(post(null, "/staff/login", Map.of("login", "ghost", "password", "x")).status()).isEqualTo(401);
        }
        assertThat(post(null, "/staff/login", Map.of("login", "ghost", "password", "x")).status()).isEqualTo(429);
    }
}
