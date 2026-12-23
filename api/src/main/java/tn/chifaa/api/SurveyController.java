package tn.chifaa.api;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.security.Access;

/** M9. Survey, one answer per wave, behind the "Survey" consent. */
@Tag(name = "M9 Survey")
@RestController
@RequestMapping("/me/survey")
public class SurveyController {

    public record SurveyState(String surveyWave, boolean answered) {
    }

    public record SurveyBody(@NotNull Set<String> unmetNeeds, @NotNull Set<String> supportSources,
                             @Min(1) @Max(5) int chifaaSatisfaction, @Size(max = 1000) String openComments) {
    }

    private final JdbcClient db;
    private final Settings settings;

    SurveyController(JdbcClient db, Settings settings) {
        this.db = db;
        this.settings = settings;
    }

    @Access.User(consent = Access.SURVEY)
    @GetMapping
    SurveyState state(@RequestAttribute Access.UserCaller user) {
        return new SurveyState(settings.surveyWave(),
                db.sql("SELECT EXISTS (SELECT 1 FROM survey_responses WHERE user_pid = ? AND survey_wave = ?)")
                        .params(user.pid(), settings.surveyWave()).query(Boolean.class).single());
    }

    @Access.User(consent = Access.SURVEY)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    void answer(@RequestAttribute Access.UserCaller user, @Valid @RequestBody SurveyBody body) {
        if (state(user).answered()) {
            throw ApiException.conflict("already_answered", "This survey was already answered");
        }
        UUID id = db.sql("""
                        INSERT INTO survey_responses (user_pid, consent_id, survey_wave, survey_date,
                                                      chifaa_satisfaction, open_comments)
                        VALUES (:pid, (SELECT consent_id FROM consents WHERE user_pid = :pid
                                       AND consent_purpose = 'Survey' AND consent_status = 'Given'),
                                :wave, CURRENT_DATE, :satisfaction, :comments) RETURNING response_id""")
                .param("pid", user.pid()).param("wave", settings.surveyWave())
                .param("satisfaction", body.chifaaSatisfaction()).param("comments", body.openComments())
                .query(UUID.class).single();
        body.unmetNeeds().forEach(need -> db.sql("INSERT INTO survey_unmet_needs VALUES (?, ?)").params(id, need).update());
        body.supportSources().forEach(source ->
                db.sql("INSERT INTO survey_support_sources VALUES (?, ?)").params(id, source).update());
    }
}
