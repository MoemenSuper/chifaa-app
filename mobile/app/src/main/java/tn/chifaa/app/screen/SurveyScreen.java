package tn.chifaa.app.screen;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.List;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Codes;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ScreenSurveyBinding;

/** M9. Survey, shown only with the survey consent. */
public class SurveyScreen extends Screen {
    private ScreenSurveyBinding ui;

    public SurveyScreen() {
        super(R.layout.screen_survey);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenSurveyBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        header(ui.header, R.string.survey_title);
        Codes.NEED.fillChips(ui.needs, List.of());
        Codes.SOURCE.fillChips(ui.sources, List.of());
        ui.send.setOnClickListener(v -> send());
    }

    private void send() {
        Models.Survey survey = new Models.Survey();
        survey.unmetNeeds = Codes.chosen(ui.needs);
        survey.supportSources = Codes.chosen(ui.sources);
        survey.chifaaSatisfaction = ui.satisfaction.getValue();
        survey.openComments = String.valueOf(ui.comments.getText()).trim();
        if (survey.chifaaSatisfaction == 0) {
            say(R.string.error_choose);
            ui.satisfaction.requestFocus();
            return;
        }
        ui.send.setEnabled(false);
        run(app().api.sendSurvey(survey), done -> {
            say(R.string.survey_done);
            getParentFragmentManager().popBackStack();
        }, (code, message) -> {
            ui.send.setEnabled(true);
            say(message);
        });
    }
}
