package tn.chifaa.app.screen;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Codes;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ScreenCareBinding;

/** M3. Care journey. Every question can be left without an answer. */
public class CareScreen extends Screen {
    static final String NO_ANSWER = "Prefer not to say";
    private ScreenCareBinding ui;

    public CareScreen() {
        super(R.layout.screen_care);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenCareBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        header(ui.header, R.string.care_title);
        ui.save.setEnabled(false);
        ui.save.setOnClickListener(v -> save());
        run(app().api.health(), this::fill);
    }

    private void fill(Models.HealthProfile health) {
        Codes.CANCER.fillMenu(ui.cancer, health.cancerType);
        Codes.PHASE.fillMenu(ui.phase, health.carePhase);
        fillPeriod(health.diagnosisPeriodBand);
        ui.year.setText(health.diagnosisYear == null ? "" : String.valueOf(health.diagnosisYear));
        Codes.FACILITY.fillMenu(ui.facility, health.facilityType);

        Codes.TREATMENT.fillChips(ui.treatments, health.treatmentTypes);
        Chip none = Codes.addChip(ui.treatments, NO_ANSWER, getString(R.string.no_answer), health.treatmentTypes.contains(NO_ANSWER));
        for (int i = 0; i < ui.treatments.getChildCount(); i++) {
            Chip chip = (Chip) ui.treatments.getChildAt(i);
            // "I prefer not to answer" and a treatment exclude each other.
            chip.setOnClickListener(v -> {
                if (!chip.isChecked()) {
                    return;
                }
                if (chip == none) {
                    ui.treatments.clearCheck();
                    none.setChecked(true);
                } else {
                    none.setChecked(false);
                }
            });
        }
        Codes.addChip(ui.fertility, "true", getString(R.string.yes), Boolean.TRUE.equals(health.fertilityInfoInterest));
        Codes.addChip(ui.fertility, "false", getString(R.string.no), Boolean.FALSE.equals(health.fertilityInfoInterest));
        Codes.addChip(ui.fertility, null, getString(R.string.no_answer), false);
        ui.save.setEnabled(true);
    }

    /** The catalogue has no "prefer not to say" for this list: an empty value means the same. */
    private void fillPeriod(String selected) {
        List<String> labels = new ArrayList<>(Codes.PERIOD.labels(requireContext()));
        labels.add(getString(R.string.no_answer));
        Codes.PERIOD.fillMenu(ui.period, selected);
        ui.period.setAdapter(new android.widget.ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, labels));
        ui.period.setOnItemClickListener((parent, v, position, id) -> ui.period.setTag(
                position < labels.size() - 1 ? Codes.PERIOD.codes(requireContext()).get(position) : null));
    }

    private void save() {
        Models.HealthProfile health = new Models.HealthProfile();
        String year = String.valueOf(ui.year.getText()).trim();
        int thisYear = LocalDate.now().getYear();
        ui.yearBox.setError(null);
        if (!year.isEmpty()) {
            health.diagnosisYear = Integer.parseInt(year);
            if (health.diagnosisYear < 1950 || health.diagnosisYear > thisYear) {
                ui.yearBox.setError(getString(R.string.care_year_error, thisYear));
                ui.year.requestFocus();
                return;
            }
        }
        health.cancerType = chosen(ui.cancer);
        health.carePhase = chosen(ui.phase);
        health.diagnosisPeriodBand = chosen(ui.period);
        health.facilityType = chosen(ui.facility);
        health.treatmentTypes = Codes.chosen(ui.treatments);
        List<String> fertility = Codes.chosen(ui.fertility);
        health.fertilityInfoInterest = fertility.isEmpty() || fertility.get(0) == null ? null : Boolean.valueOf(fertility.get(0));
        ui.save.setEnabled(false);
        run(app().api.saveHealth(health), saved -> {
            say(R.string.saved);
            getParentFragmentManager().popBackStack();
        }, (code, message) -> {
            ui.save.setEnabled(true);
            say(message);
        });
    }

    private static String chosen(MaterialAutoCompleteTextView menu) {
        return Codes.chosen(menu);
    }
}
