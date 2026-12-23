package tn.chifaa.api.staff;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.ApiException;
import tn.chifaa.api.security.Access;
import tn.chifaa.api.security.OneTimeCodes;
import tn.chifaa.api.security.Tokens;

/** B1. Staff login (password, then a code) and staff accounts. */
@Tag(name = "B1 Staff accounts")
@RestController
@RequestMapping("/staff")
public class StaffAccountController {
    public static final BCryptPasswordEncoder PASSWORDS = new BCryptPasswordEncoder();
    /** Compared when the login is unknown, so that the answer takes the same time as for a known one. */
    private static final String FAKE_HASH = PASSWORDS.encode("nobody");

    public record LoginBody(@NotBlank String login, @NotBlank String password) {
    }

    /** token is set when the account has no second factor. Otherwise ticket and the simulated code are. */
    public record LoginResult(String token, String ticket, String code) {
    }

    public record CodeBody(@NotBlank String ticket, @NotBlank String code) {
    }

    public record Me(String staffId, String role) {
    }

    public record Account(String staffId, String login, String role, boolean mfaEnabled, boolean active,
                          OffsetDateTime createdAt) {
    }

    public record NewAccount(@NotBlank String staffId, @NotBlank String login,
                             @NotBlank @Size(min = 12, max = 72) String password, @NotBlank String role) {
    }

    private record Credentials(String staffId, String passwordHash, boolean mfaEnabled) {
    }

    private final JdbcClient db;
    private final OneTimeCodes codes;
    private final Tokens tokens;

    StaffAccountController(JdbcClient db, OneTimeCodes codes, Tokens tokens) {
        this.db = db;
        this.codes = codes;
        this.tokens = tokens;
    }

    @Access.Public
    @PostMapping("/login")
    LoginResult login(@Valid @RequestBody LoginBody body) {
        String attempts = "password:" + body.login();
        codes.refuseIfBlocked(attempts);
        Optional<Credentials> found = db.sql("SELECT staff_id, password_hash, mfa_enabled FROM staff WHERE login = ? AND active")
                .param(body.login()).query(Credentials.class).optional();
        boolean right = PASSWORDS.matches(body.password(), found.map(Credentials::passwordHash).orElse(FAKE_HASH));
        if (found.isEmpty() || !right) {
            codes.recordFailure(attempts);
            throw ApiException.unauthorized("wrong_login", "Wrong login or password");
        }
        String id = found.get().staffId();
        if (!found.get().mfaEnabled()) {
            return new LoginResult(tokens.create(Tokens.STAFF, id), null, null);
        }
        return new LoginResult(null, tokens.create(Tokens.SECOND_FACTOR, id), codes.issue("staff:" + id));
    }

    @Access.Public
    @PostMapping("/login/code")
    LoginResult secondFactor(@Valid @RequestBody CodeBody body) {
        String id = tokens.read(body.ticket(), Tokens.SECOND_FACTOR);
        codes.verify("staff:" + id, body.code());
        return new LoginResult(tokens.create(Tokens.STAFF, id), null, null);
    }

    @Access.Staff
    @GetMapping("/me")
    Me me(@RequestAttribute Access.StaffCaller staff) {
        return new Me(staff.id(), staff.role());
    }

    @Access.Staff(Access.ADMIN)
    @GetMapping("/accounts")
    List<Account> accounts() {
        return db.sql("SELECT * FROM staff ORDER BY staff_id").query(Account.class).list();
    }

    @Access.Staff(Access.ADMIN)
    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    void create(@Valid @RequestBody NewAccount body) {
        db.sql("INSERT INTO staff (staff_id, login, password_hash, role) VALUES (?, ?, ?, ?)")
                .params(body.staffId(), body.login(), PASSWORDS.encode(body.password()), body.role()).update();
    }

    /** An account is never deleted, only switched off, so its past actions keep an author. */
    @Access.Staff(Access.ADMIN)
    @PostMapping("/accounts/{id}/{state}")
    void setActive(@RequestAttribute Access.StaffCaller staff, @PathVariable String id, @PathVariable String state) {
        if (!state.equals("activate") && !state.equals("deactivate")) {
            throw ApiException.notFound("Action");
        }
        if (id.equals(staff.id())) {
            throw ApiException.conflict("own_account", "You cannot switch off your own account");
        }
        if (db.sql("UPDATE staff SET active = ? WHERE staff_id = ?").params(state.equals("activate"), id).update() == 0) {
            throw ApiException.notFound("Account");
        }
    }
}
