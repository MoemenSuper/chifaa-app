package tn.chifaa.app.screen;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ItemRowBinding;
import tn.chifaa.app.databinding.ScreenListBinding;

/** M8. The quizzes, with the best score of each. */
public class GameListScreen extends Screen {
    private ScreenListBinding ui;
    private Rows<Models.GameModule> rows;

    public GameListScreen() {
        super(R.layout.screen_list);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenListBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        header(ui.header, R.string.game_list_title);
        ui.intro.setText(R.string.game_list_text);
        visible(ui.intro, true);
        rows = new Rows<>(R.layout.item_row, (line, game) -> {
            ItemRowBinding row = ItemRowBinding.bind(line);
            tiles(row, GameScreen.pattern(requireContext(), game.moduleId), game.moduleId.hashCode());
            row.rowTitle.setText(game.title);
            row.rowText.setText(game.bestScore == null ? getString(R.string.game_not_started)
                    : getString(R.string.game_best, game.bestScore));
            line.setOnClickListener(v -> main().open(GameScreen.of(game.moduleId)));
        });
        ui.list.setAdapter(rows);
        load();
    }

    private void load() {
        ui.state.loading();
        run(app().api.games(language()), games -> {
            ui.state.hide();
            rows.show(games);
        }, (code, message) -> ui.state.error(message, this::load));
    }
}
