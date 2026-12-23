package tn.chifaa.api;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.security.Access;
import tn.chifaa.api.security.PhoneVault;

/** M2. Profile. */
@Tag(name = "M2 Profile")
@RestController
@RequestMapping("/me")
public class ProfileController {

    /** consents lists the active purposes, so the app knows which sections to show. */
    public record Profile(String displayName, String ageBand, String governorate, String preferredLanguage,
                          LocalDate registrationDate, List<String> consents, String consentVersion) {
    }

    public record ProfileBody(@Size(max = 60) String displayName, @NotBlank String ageBand,
                              @NotBlank String governorate, @NotBlank String preferredLanguage) {
    }

    private final JdbcClient db;
    private final PhoneVault vault;
    private final Settings settings;

    ProfileController(JdbcClient db, PhoneVault vault, Settings settings) {
        this.db = db;
        this.vault = vault;
        this.settings = settings;
    }

    @Access.User(evenWithoutService = true)
    @GetMapping
    Profile read(@RequestAttribute Access.UserCaller user) {
        List<String> consents = db.sql("""
                        SELECT consent_purpose FROM consents
                        WHERE user_pid = ? AND consent_status = 'Given' ORDER BY consent_purpose""")
                .param(user.pid()).query(String.class).list();
        return db.sql("SELECT * FROM users JOIN identities USING (user_pid) WHERE user_pid = ?").param(user.pid())
                .query((row, n) -> new Profile(vault.decrypt(row.getBytes("display_name_enc")),
                        row.getString("age_band"), row.getString("governorate"), row.getString("preferred_language"),
                        row.getObject("registration_date", LocalDate.class), consents, settings.consentVersion()))
                .single();
    }

    @Access.User
    @PutMapping
    @Transactional
    Profile update(@RequestAttribute Access.UserCaller user, @Valid @RequestBody ProfileBody body) {
        db.sql("UPDATE users SET age_band = ?, governorate = ?, preferred_language = ? WHERE user_pid = ?")
                .params(body.ageBand(), body.governorate(), body.preferredLanguage(), user.pid()).update();
        db.sql("UPDATE identities SET display_name_enc = ? WHERE user_pid = ?")
                .params(vault.encrypt(body.displayName()), user.pid()).update();
        return read(user);
    }
}
