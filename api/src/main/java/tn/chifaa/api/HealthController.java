package tn.chifaa.api;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.security.Access;

/** M3. Health space. Every endpoint here requires the "Health data" consent. */
@Tag(name = "M3 Health space")
@RestController
@RequestMapping("/me/health")
public class HealthController {
    private static final String NO_ANSWER = "Prefer not to say";

    /** A null field means she prefers not to say. */
    public record HealthProfile(String cancerType, String carePhase, String diagnosisPeriodBand,
                                Integer diagnosisYear, String facilityType, Boolean fertilityInfoInterest,
                                Set<String> treatmentTypes) {
    }

    public record Checkin(UUID checkinId, LocalDate checkinDate, List<String> sideEffects) {
    }

    public record CheckinBody(@NotNull @PastOrPresent LocalDate checkinDate, @NotNull Set<String> sideEffects) {
    }

    private final JdbcClient db;

    HealthController(JdbcClient db) {
        this.db = db;
    }

    @Access.User(consent = Access.HEALTH)
    @GetMapping
    HealthProfile read(@RequestAttribute Access.UserCaller user) {
        return db.sql("""
                        SELECT h.*, ARRAY(SELECT treatment_type::text FROM health_profile_treatments t
                                          WHERE t.user_pid = h.user_pid ORDER BY 1) AS treatments
                        FROM health_profiles h WHERE user_pid = ?""").param(user.pid())
                .query((row, n) -> new HealthProfile(row.getString("cancer_type"), row.getString("care_phase"),
                        row.getString("diagnosis_period_band"), (Integer) row.getObject("diagnosis_year"),
                        row.getString("facility_type"), (Boolean) row.getObject("fertility_info_interest"),
                        Set.copyOf(texts(row, "treatments"))))
                .optional().orElse(new HealthProfile(null, null, null, null, null, null, Set.of()));
    }

    @Access.User(consent = Access.HEALTH)
    @PutMapping
    @Transactional
    HealthProfile save(@RequestAttribute Access.UserCaller user, @Valid @RequestBody HealthProfile body) {
        Set<String> treatments = body.treatmentTypes() == null ? Set.of() : body.treatmentTypes();
        if (treatments.contains(NO_ANSWER) && treatments.size() > 1) {
            throw ApiException.badRequest("invalid_value", "'Prefer not to say' excludes the other treatments");
        }
        db.sql("""
                INSERT INTO health_profiles (user_pid, cancer_type, care_phase, diagnosis_period_band, diagnosis_year,
                                             facility_type, fertility_info_interest, health_consent_version)
                VALUES (:pid, :cancer, :phase, :period, :year, :facility, :fertility,
                        (SELECT consent_version FROM consents
                         WHERE user_pid = :pid AND consent_purpose = 'Health data' AND consent_status = 'Given'))
                ON CONFLICT (user_pid) DO UPDATE SET
                    cancer_type = EXCLUDED.cancer_type, care_phase = EXCLUDED.care_phase,
                    diagnosis_period_band = EXCLUDED.diagnosis_period_band, diagnosis_year = EXCLUDED.diagnosis_year,
                    facility_type = EXCLUDED.facility_type, fertility_info_interest = EXCLUDED.fertility_info_interest,
                    health_consent_version = EXCLUDED.health_consent_version, updated_at = now()""")
                .param("pid", user.pid()).param("cancer", body.cancerType()).param("phase", body.carePhase())
                .param("period", body.diagnosisPeriodBand()).param("year", body.diagnosisYear())
                .param("facility", body.facilityType()).param("fertility", body.fertilityInfoInterest()).update();
        db.sql("DELETE FROM health_profile_treatments WHERE user_pid = ?").param(user.pid()).update();
        for (String treatment : treatments) {
            db.sql("INSERT INTO health_profile_treatments VALUES (?, ?)").params(user.pid(), treatment).update();
        }
        return read(user);
    }

    @Access.User(consent = Access.HEALTH)
    @GetMapping("/checkins")
    List<Checkin> checkins(@RequestAttribute Access.UserCaller user) {
        return db.sql("""
                        SELECT c.*, ARRAY(SELECT side_effect::text FROM checkin_side_effects e
                                          WHERE e.checkin_id = c.checkin_id ORDER BY 1) AS effects
                        FROM health_checkins c WHERE user_pid = ? ORDER BY checkin_date DESC, checkin_id""")
                .param(user.pid())
                .query((row, n) -> new Checkin(row.getObject("checkin_id", UUID.class),
                        row.getObject("checkin_date", LocalDate.class), texts(row, "effects")))
                .list();
    }

    @Access.User(consent = Access.HEALTH)
    @PostMapping("/checkins")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Checkin addCheckin(@RequestAttribute Access.UserCaller user, @Valid @RequestBody CheckinBody body) {
        UUID id = db.sql("INSERT INTO health_checkins (user_pid, checkin_date) VALUES (?, ?) RETURNING checkin_id")
                .params(user.pid(), body.checkinDate()).query(UUID.class).single();
        for (String effect : body.sideEffects()) {
            db.sql("INSERT INTO checkin_side_effects VALUES (?, ?)").params(id, effect).update();
        }
        return new Checkin(id, body.checkinDate(), body.sideEffects().stream().sorted().toList());
    }

    static List<String> texts(ResultSet row, String column) throws SQLException {
        return List.of((String[]) row.getArray(column).getArray());
    }
}
