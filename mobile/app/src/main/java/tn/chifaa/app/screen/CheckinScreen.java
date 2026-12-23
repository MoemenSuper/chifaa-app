package tn.chifaa.app.screen;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointBackward;
import com.google.android.material.datepicker.MaterialDatePicker;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Codes;
import tn.chifaa.app.Dates;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ScreenCheckinBinding;

/** M3. Today's check-in: tap what you feel, save. */
public class CheckinScreen extends Screen {
    private static final String DATE = "date";
    private ScreenCheckinBinding ui;
    private LocalDate date;

    public CheckinScreen() {
        super(R.layout.screen_checkin);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenCheckinBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        header(ui.header, R.string.checkin_title);
        // The API checks the date in UTC, so "today" is counted the same way here.
        date = state == null ? LocalDate.now(ZoneOffset.UTC) : LocalDate.parse(state.getString(DATE));
        showDate();
        ui.date.setOnClickListener(v -> pickDate());
        Codes.EFFECT.fillChips(ui.effects, List.of());
        ui.effects.setOnCheckedStateChangeListener((group, ids) -> showPlant());
        showPlant();
        ui.save.setOnClickListener(v -> save());
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        state.putString(DATE, date.toString());
    }

    private void showDate() {
        ui.date.setText(getString(R.string.checkin_date, Dates.full(requireContext(), date.toString())));
    }

    private void pickDate() {
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setSelection(date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
                .setCalendarConstraints(new CalendarConstraints.Builder().setValidator(DateValidatorPointBackward.now()).build())
                .build();
        picker.addOnPositiveButtonClickListener(chosen -> {
            date = Instant.ofEpochMilli(chosen).atZone(ZoneOffset.UTC).toLocalDate();
            showDate();
            showPlant();
        });
        picker.show(getParentFragmentManager(), "date");
    }

    private Models.Checkin checkin() {
        Models.Checkin checkin = new Models.Checkin();
        checkin.checkinDate = date.toString();
        checkin.sideEffects = Codes.chosen(ui.effects);
        return checkin;
    }

    /** One more leaf for each effect: the page explains the drawing of the health space without a word. */
    private void showPlant() {
        ui.plant.setCheckins(List.of(checkin()));
    }

    private void save() {
        ui.save.setEnabled(false);
        run(app().api.addCheckin(checkin()), saved -> {
            say(R.string.saved);
            getParentFragmentManager().popBackStack();
        }, (code, message) -> {
            ui.save.setEnabled(true);
            say(message);
        });
    }
}
