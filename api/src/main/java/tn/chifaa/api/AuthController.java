package tn.chifaa.api;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.security.Access;
import tn.chifaa.api.security.OneTimeCodes;
import tn.chifaa.api.security.PhoneVault;
import tn.chifaa.api.security.Tokens;

/** M1. Sign-up and login by phone, with a simulated SMS. */
@Tag(name = "M1 Sign-up and login")
@RestController
@RequestMapping("/auth")
public class AuthController {

    public record PhoneBody(@NotBlank String phone) {
    }

    public record CodeSent(boolean simulated, String code) {
    }

    public record VerifyBody(@NotBlank String phone, @NotBlank String code) {
    }

    /** Known number: token is set. New number: signupToken is set and the app continues the sign-up. */
    public record Verified(String token, String signupToken) {
    }

    public record RegisterBody(
            @NotBlank String signupToken,
            boolean ageConfirmed,
            @NotBlank String ageBand,
            @NotBlank String governorate,
            @NotBlank String preferredLanguage,
            @Size(max = 60) String displayName,
            @NotNull String consentVersion,
            boolean serviceConsent,
            boolean healthConsent,
            boolean surveyConsent) {
    }

    public record Registered(String token) {
    }

    private final JdbcClient db;
    private final OneTimeCodes codes;
    private final PhoneVault vault;
    private final Tokens tokens;
    private final Consents consents;

    AuthController(JdbcClient db, OneTimeCodes codes, PhoneVault vault, Tokens tokens, Consents consents) {
        this.db = db;
        this.codes = codes;
        this.vault = vault;
        this.tokens = tokens;
        this.consents = consents;
    }

    @Access.Public
    @PostMapping("/code")
    CodeSent sendCode(@Valid @RequestBody PhoneBody body) {
        String phone = PhoneVault.normalize(body.phone());
        return new CodeSent(true, codes.issue("sms:" + vault.hash(phone)));
    }

    @Access.Public
    @PostMapping("/verify")
    Verified verify(@Valid @RequestBody VerifyBody body) {
        String phone = PhoneVault.normalize(body.phone());
        String hash = vault.hash(phone);
        codes.verify("sms:" + hash, body.code());
        Optional<UUID> known = db.sql("SELECT user_pid FROM identities WHERE phone_hash = ?")
                .param(hash).query(UUID.class).optional();
        if (known.isPresent()) {
            return new Verified(tokens.create(Tokens.USER, known.get().toString()), null);
        }
        // The verified number travels encrypted inside the token until the account is created.
        String sealedPhone = Base64.getEncoder().encodeToString(vault.encrypt(phone));
        return new Verified(null, tokens.create(Tokens.SIGNUP, sealedPhone));
    }

    @Access.Public
    @PostMapping("/register")
    @Transactional
    Registered register(@Valid @RequestBody RegisterBody body) {
        String phone = vault.decrypt(Base64.getDecoder().decode(tokens.read(body.signupToken(), Tokens.SIGNUP)));
        if (!body.ageConfirmed()) {
            throw ApiException.forbidden("adults_only", "The app is for women aged 18 and over");
        }
        if (!body.serviceConsent()) {
            throw ApiException.forbidden("service_consent_required", "The service cannot work without this consent");
        }
        UUID pid = db.sql("""
                        INSERT INTO users (age_band, governorate, preferred_language, access_channel,
                                           age_confirmed_18plus, last_active_date)
                        VALUES (:age, :governorate, :language, 'App', TRUE, CURRENT_DATE) RETURNING user_pid""")
                .param("age", body.ageBand()).param("governorate", body.governorate())
                .param("language", body.preferredLanguage()).query(UUID.class).single();
        db.sql("INSERT INTO identities (user_pid, phone_number_enc, phone_hash, display_name_enc) VALUES (?, ?, ?, ?)")
                .params(pid, vault.encrypt(phone), vault.hash(phone), vault.encrypt(body.displayName())).update();

        consents.give(pid, Access.SERVICE, body.consentVersion());
        if (body.healthConsent()) {
            consents.give(pid, Access.HEALTH, body.consentVersion());
        }
        if (body.surveyConsent()) {
            consents.give(pid, Access.SURVEY, body.consentVersion());
        }
        return new Registered(tokens.create(Tokens.USER, pid.toString()));
    }
}
