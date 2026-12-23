package tn.chifaa.app.screen;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Codes;
import tn.chifaa.app.Dates;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ItemCheckinBinding;
import tn.chifaa.app.databinding.ScreenHealthBinding;

/** M3. Health space: check-ins as a chart and a list, then the care journey. Nothing here is saved on the phone. */
public class HealthScreen extends Screen {
    private ScreenHealthBinding ui;

    public HealthScreen() {
        super(R.layout.screen_health);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenHealthBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        header(ui.header, R.string.health_title);
        ui.checkin.setOnClickListener(v -> main().open(new CheckinScreen()));
        ui.edit.setOnClickListener(v -> main().open(new CareScreen()));
        load();
    }

    private void load() {
        ui.state.loading();
        run(app().api.checkins(), checkins -> run(app().api.health(), health -> {
            ui.state.hide();
            visible(ui.body, true);
            show(checkins);
            show(health);
        }, this::failed), this::failed);
    }

    private void failed(String code, int message) {
        ui.state.error(message, this::load);
    }

    private void show(List<Models.Checkin> checkins) {
        boolean any = !checkins.isEmpty();
        visible(ui.garden, any);
        visible(ui.historyTitle, any);
        ui.chartLabel.setText(any ? R.string.health_chart : R.string.health_never);
        ui.chart.setCheckins(checkins);
        ui.history.removeAllViews();
        for (Models.Checkin checkin : checkins) {
            ItemCheckinBinding row = ItemCheckinBinding.inflate(getLayoutInflater(), ui.history, true);
            row.checkinDay.setText(Dates.full(requireContext(), checkin.checkinDate));
            row.checkinEffects.setText(checkin.sideEffects.isEmpty() ? getString(R.string.health_none)
                    : Codes.EFFECT.labels(requireContext(), checkin.sideEffects));
        }
    }

    private void show(Models.HealthProfile health) {
        List<String> lines = new ArrayList<>();
        add(lines, R.string.care_cancer, Codes.CANCER, health.cancerType);
        add(lines, R.string.care_phase, Codes.PHASE, health.carePhase);
        add(lines, R.string.care_period, Codes.PERIOD, health.diagnosisPeriodBand);
        if (health.diagnosisYear != null) {
            lines.add(getString(R.string.label_value, getString(R.string.care_year), String.valueOf(health.diagnosisYear)));
        }
        add(lines, R.string.care_facility, Codes.FACILITY, health.facilityType);
        if (!health.treatmentTypes.isEmpty() && !health.treatmentTypes.contains(CareScreen.NO_ANSWER)) {
            lines.add(getString(R.string.label_value, getString(R.string.care_treatments),
                    Codes.TREATMENT.labels(requireContext(), health.treatmentTypes)));
        }
        ui.journey.setText(lines.isEmpty() ? getString(R.string.health_journey_empty) : String.join("\n", lines));
    }

    private void add(List<String> lines, int label, Codes list, String code) {
        if (code != null && !code.equals(CareScreen.NO_ANSWER)) {
            lines.add(getString(R.string.label_value, getString(label), list.label(requireContext(), code)));
        }
    }
}
