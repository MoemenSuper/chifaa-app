package tn.chifaa.app.screen;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.material.button.MaterialButton;
import java.util.ArrayList;
import java.util.List;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Codes;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ItemCheckinBinding;
import tn.chifaa.app.databinding.ScreenGameBinding;
import tn.chifaa.app.view.TileDrawable;

/** M8. One quiz: questions, lesson, the same questions, then the explanations. The API computes the score. */
public class GameScreen extends Screen {
    private static final String ID = "id";

    private ScreenGameBinding ui;
    private Models.GameModule game;
    private final List<Integer> answers = new ArrayList<>();
    /** null before the lesson, set after it. */
    private String attempt;

    public GameScreen() {
        super(R.layout.screen_game);
    }

    static GameScreen of(String id) {
        return with(new GameScreen(), ID, id);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenGameBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        TileDrawable.show(ui.tiles, pattern(requireContext(), argument(ID)), argument(ID).hashCode(), 96);
        ui.back.setOnClickListener(v -> getParentFragmentManager().popBackStack());
        load();
    }

    /** Each quiz always wears the same tiles, in the list and on its own page. */
    static String pattern(Context context, String id) {
        List<String> topics = Codes.TOPIC.codes(context);
        return topics.get(Math.floorMod(id.hashCode(), topics.size()));
    }

    private void load() {
        ui.state.loading();
        run(app().api.game(argument(ID), language()), loaded -> {
            game = loaded;
            ui.title.setText(game.title);
            question();
        }, (code, message) -> ui.state.error(message, this::load));
    }

    private void page(int stage, String text) {
        page(getString(stage), text);
    }

    private void page(String stage, String text) {
        ui.state.hide();
        visible(ui.body, true);
        ui.stage.setText(stage);
        ui.text.setText(text);
        ui.choices.removeAllViews();
        visible(ui.next, false);
        ui.getRoot().scrollTo(0, 0);
    }

    private void question() {
        int index = answers.size();
        Models.GameQuestion question = game.questions.get(index);
        page(getString(R.string.two_parts, getString(attempt == null ? R.string.game_before : R.string.game_after),
                getString(R.string.game_question, index + 1, game.questions.size())), question.text);
        for (int i = 0; i < question.choices.size(); i++) {
            int choice = i;
            MaterialButton button = (MaterialButton) getLayoutInflater().inflate(R.layout.item_answer, ui.choices, false);
            button.setText(question.choices.get(i));
            button.setOnClickListener(v -> {
                answers.add(choice);
                if (answers.size() < game.questions.size()) {
                    question();
                } else {
                    send();
                }
            });
            ui.choices.addView(button);
        }
    }

    private void send() {
        visible(ui.body, false);
        ui.state.loading();
        Models.Answers sent = new Models.Answers(new ArrayList<>(answers));
        BaseActivity.OnError failed = (code, message) -> ui.state.error(message, this::send);
        if (attempt == null) {
            run(app().api.startGame(game.moduleId, sent), started -> {
                attempt = started.attemptId;
                lesson(started.preScore);
            }, failed);
        } else {
            run(app().api.finishGame(attempt, language(), sent), this::result, failed);
        }
    }

    private void lesson(int score) {
        page(R.string.game_lesson, game.lesson);
        TextView note = ItemCheckinBinding.inflate(getLayoutInflater(), ui.choices, true).checkinDay;
        note.setText(getString(R.string.game_pre_score, score));
        next(R.string.game_again, () -> {
            answers.clear();
            question();
        });
    }

    private void result(Models.GameResult result) {
        page(getString(R.string.game_result_from, result.preScore), getString(R.string.game_result, result.quizScore));
        ui.text.setTextAppearance(R.style.Text_Display);
        for (Models.Correction correction : result.corrections) {
            ItemCheckinBinding row = ItemCheckinBinding.inflate(getLayoutInflater(), ui.choices, true);
            row.checkinDay.setText(correction.question);
            String verdict = correction.right ? getString(R.string.game_right)
                    : getString(R.string.game_wrong, correction.chosen, correction.correct);
            row.checkinEffects.setText(getString(R.string.two_lines, verdict, correction.explanation));
        }
        next(R.string.game_finish, () -> getParentFragmentManager().popBackStack());
    }

    private void next(int label, Runnable action) {
        visible(ui.next, true);
        ui.next.setText(label);
        ui.next.setOnClickListener(v -> action.run());
    }
}
