package tn.chifaa.api;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.security.Access;

/**
 * M8. Educational game: a quiz, a short lesson, the same quiz again.
 * The spec has no table for questions, so they live in game/questions.json. Scores are computed here, not in the app.
 */
@Tag(name = "M8 Game")
@RestController
@RequestMapping("/game")
public class GameController {

    record StoredQuestion(String text, List<String> choices, int correct, String explanation) {
    }

    record StoredModule(String title, String lesson, List<StoredQuestion> questions) {
    }

    public record ModuleSummary(String moduleId, String title, int attempts, Integer bestScore, Integer firstScore) {
    }

    public record Question(String text, List<String> choices) {
    }

    public record Module(String moduleId, String title, String lesson, List<Question> questions) {
    }

    /** One chosen position per question. */
    public record Answers(@NotNull List<Integer> choices) {
    }

    public record Started(UUID attemptId, int preScore) {
    }

    public record Correction(String question, String chosen, String correct, boolean right, String explanation) {
    }

    public record Result(int preScore, int quizScore, List<Correction> corrections) {
    }

    private record Attempt(String moduleId, int preScore) {
    }

    private final JdbcClient db;
    /** module -> language (fr, ar) -> content */
    private final Map<String, Map<String, StoredModule>> modules;

    GameController(JdbcClient db, ObjectMapper json) throws IOException {
        this.db = db;
        this.modules = json.readValue(new ClassPathResource("game/questions.json").getInputStream(), new TypeReference<>() {
        });
    }

    @Access.User
    @GetMapping("/modules")
    List<ModuleSummary> list(@RequestAttribute Access.UserCaller user, @RequestParam(defaultValue = "fr") String lang) {
        return db.sql("""
                        SELECT m.module_id, count(a.*)::int AS attempts, max(a.quiz_score)::int AS best,
                               min(a.pre_score) FILTER (WHERE a.attempt_number = 1)::int AS first
                        FROM game_modules m LEFT JOIN game_attempts a
                             ON a.module_id = m.module_id AND a.user_pid = ? AND a.completion_status = 'Completed'
                        WHERE m.active GROUP BY m.module_id ORDER BY m.module_id""").param(user.pid())
                .query((row, n) -> new ModuleSummary(row.getString("module_id"),
                        module(row.getString("module_id"), lang).title(), row.getInt("attempts"),
                        (Integer) row.getObject("best"), (Integer) row.getObject("first")))
                .list();
    }

    @Access.User
    @GetMapping("/modules/{id}")
    Module read(@PathVariable String id, @RequestParam(defaultValue = "fr") String lang) {
        StoredModule module = module(id, lang);
        return new Module(id, module.title(), module.lesson(),
                module.questions().stream().map(q -> new Question(q.text(), q.choices())).toList());
    }

    @Access.User
    @PostMapping("/modules/{id}/attempts")
    @ResponseStatus(HttpStatus.CREATED)
    Started start(@RequestAttribute Access.UserCaller user, @PathVariable String id, @RequestBody Answers body) {
        int score = score(module(id, "fr"), body);
        return db.sql("""
                        INSERT INTO game_attempts (user_pid, module_id, attempt_number, pre_score, completion_status)
                        VALUES (:pid, :module, (SELECT COALESCE(max(attempt_number), 0) + 1 FROM game_attempts
                                                WHERE user_pid = :pid AND module_id = :module), :score, 'Started')
                        RETURNING attempt_id, pre_score""")
                .param("pid", user.pid()).param("module", id).param("score", score).query(Started.class).single();
    }

    @Access.User
    @PostMapping("/attempts/{id}/finish")
    @Transactional
    Result finish(@RequestAttribute Access.UserCaller user, @PathVariable UUID id, @RequestBody Answers body,
                  @RequestParam(defaultValue = "fr") String lang) {
        Attempt attempt = db.sql("""
                        SELECT module_id, pre_score FROM game_attempts
                        WHERE attempt_id = ? AND user_pid = ? AND completion_status = 'Started' FOR UPDATE""")
                .params(id, user.pid()).query(Attempt.class).optional()
                .orElseThrow(() -> ApiException.notFound("Started attempt"));
        StoredModule module = module(attempt.moduleId(), lang);
        int score = score(module, body);
        db.sql("""
                UPDATE game_attempts SET quiz_score = ?, completion_status = 'Completed', completed_at = now()
                WHERE attempt_id = ?""").params(score, id).update();
        List<Correction> corrections = IntStream.range(0, module.questions().size()).mapToObj(i -> {
            StoredQuestion q = module.questions().get(i);
            int chosen = body.choices().get(i);
            return new Correction(q.text(), q.choices().get(chosen), q.choices().get(q.correct()),
                    chosen == q.correct(), q.explanation());
        }).toList();
        return new Result(attempt.preScore(), score, corrections);
    }

    private StoredModule module(String id, String lang) {
        Map<String, StoredModule> translations = modules.get(id);
        if (translations == null) {
            throw ApiException.notFound("Module");
        }
        return translations.getOrDefault(lang, translations.get("fr"));
    }

    static int score(StoredModule module, Answers answers) {
        List<StoredQuestion> questions = module.questions();
        List<Integer> choices = answers.choices();
        if (choices == null || choices.size() != questions.size() || IntStream.range(0, questions.size()).anyMatch(i ->
                choices.get(i) == null || choices.get(i) < 0 || choices.get(i) >= questions.get(i).choices().size())) {
            throw ApiException.badRequest("invalid_input", "One valid choice per question is expected");
        }
        long right = IntStream.range(0, questions.size()).filter(i -> choices.get(i) == questions.get(i).correct()).count();
        return Math.round(100f * right / questions.size());
    }
}
