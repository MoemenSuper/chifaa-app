package tn.chifaa.app.screen;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.time.LocalDate;
import java.util.List;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Codes;
import tn.chifaa.app.Dates;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ScreenHomeBinding;
import tn.chifaa.app.view.TileDrawable;

/** First page: a greeting, a question, and what makes sense today. */
public class HomeScreen extends Screen {
    private ScreenHomeBinding ui;

    public HomeScreen() {
        super(R.layout.screen_home);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenHomeBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        ui.rose.setPetals(5);
        // At the top of the page the pink header fills the status bar.
        main().coverStatusBar(false);
        view.setOnScrollChangeListener((v, x, y, oldX, oldY) -> main().coverStatusBar(y > 0));
        ui.date.setText(Dates.today(requireContext()));
        ui.help.setOnClickListener(v -> main().openHelp());
        ui.ask.setOnClickListener(v -> main().openTab(R.id.nav_chat));
        ui.checkin.setOnClickListener(v -> main().open(new CheckinScreen()));
        ui.openHealth.setOnClickListener(v -> main().open(new HealthScreen()));
        tiles(ui.game, "Nutrition", 2);
        tiles(ui.survey, "Emotional support", 1);
        ui.game.rowTitle.setText(R.string.game_title);
        ui.game.rowText.setText(R.string.game_text);
        ui.game.getRoot().setOnClickListener(v -> main().open(new GameListScreen()));
        ui.survey.rowTitle.setText(R.string.survey_title);
        ui.survey.rowText.setText(R.string.survey_text);
        ui.survey.getRoot().setOnClickListener(v -> main().open(new SurveyScreen()));

        greet(app().session.profile);
        run(app().api.profile(), profile -> {
            app().session.profile = profile;
            greet(profile);
            if (!profile.allows("Service use")) {
                getParentFragmentManager().beginTransaction().replace(R.id.screen, new DataScreen()).commit();
                return;
            }
            // Hidden, not greyed out, when the consent is missing.
            visible(ui.health, profile.allows("Health data"));
            if (profile.allows("Health data")) {
                health();
            } else {
                suggest(null);
            }
            if (profile.allows("Survey")) {
                run(app().api.surveyState(), survey -> {
                    visible(ui.survey.getRoot(), !survey.answered);
                    visible(ui.surveyLine, !survey.answered);
                });
            }
        });
        // Kept up to date for the days without a network.
        run(app().api.organisations(), app().cache::saveDirectory, (code, message) -> { });
        run(app().api.helpResources(), app().cache::saveHelp, (code, message) -> { });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        main().coverStatusBar(true);
    }

    private void greet(Models.Profile profile) {
        ui.hello.setText(profile == null || profile.displayName == null ? getString(R.string.hello)
                : getString(R.string.hello_name, profile.displayName));
    }

    private void health() {
        run(app().api.checkins(), checkins -> {
            visible(ui.chart, !checkins.isEmpty());
            visible(ui.chartLabel, !checkins.isEmpty());
            ui.chart.setCheckins(checkins);
            ui.healthText.setText(checkins.isEmpty() ? getString(R.string.health_never)
                    : getString(R.string.health_last, Dates.full(requireContext(), checkins.get(0).checkinDate)));
        });
        run(app().api.health(), health -> suggest(Boolean.TRUE.equals(health.fertilityInfoInterest) ? "Fertility" : null));
    }

    /** One sheet a day: about fertility if she asked for it, otherwise a different one each day. */
    private void suggest(String topic) {
        String language = language().equals("ar") ? "MSA" : "French";
        run(app().api.sheets(language, topic, null), (List<Models.SheetSummary> sheets) -> {
            visible(ui.read, !sheets.isEmpty());
            if (sheets.isEmpty()) {
                return;
            }
            Models.SheetSummary sheet = sheets.get((int) (LocalDate.now().toEpochDay() % sheets.size()));
            ui.readLabel.setText(topic == null ? R.string.read_today : R.string.read_fertility);
            TileDrawable.show(ui.readTiles, sheet.topic, sheet.look(), 72);
            ui.readTitle.setText(sheet.title);
            ui.readTopic.setText(Codes.TOPIC.label(requireContext(), sheet.topic));
            ui.read.setOnClickListener(v -> main().open(SheetScreen.of(sheet.contentId)));
        });
    }
}
