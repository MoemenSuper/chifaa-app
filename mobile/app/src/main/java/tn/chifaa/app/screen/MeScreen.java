package tn.chifaa.app.screen;

import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.biometric.BiometricManager;
import androidx.core.os.LocaleListCompat;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Codes;
import tn.chifaa.app.MainActivity;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ScreenMeBinding;

/** M2. Profile, reading comfort, app lock, and the way to "My data". */
public class MeScreen extends Screen {
    private ScreenMeBinding ui;

    public MeScreen() {
        super(R.layout.screen_me);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenMeBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        ui.data.setOnClickListener(v -> main().open(new DataScreen()));
        ui.save.setEnabled(false);
        ui.save.setOnClickListener(v -> save());
        run(app().api.profile(), this::fill);

        String current = language();
        for (String[] choice : new String[][] {{"fr", "Français"}, {"ar", "العربية"}}) {
            Codes.addChip(ui.appLanguage, choice[0], choice[1], choice[0].equals(current)).setOnClickListener(v ->
                    // "ar-TN" and not "ar": Tunisians write 1 2 3, not ١ ٢ ٣.
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(choice[0].equals("ar") ? "ar-TN" : "fr")));
        }

        ui.textSize.setValue(app().session.textSize());
        ui.textSize.addOnChangeListener((slider, value, fromUser) -> {
            // Preview at once; the whole app follows when the finger leaves the slider.
            float normal = 17 * getResources().getConfiguration().fontScale / app().session.textScale();
            ui.sample.setTextSize(TypedValue.COMPLEX_UNIT_DIP, normal * (1f + 0.15f * value));
            if (!slider.isPressed()) {
                apply((int) value);
            }
        });
        ui.textSize.addOnSliderTouchListener(new com.google.android.material.slider.Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull com.google.android.material.slider.Slider slider) {
            }

            @Override
            public void onStopTrackingTouch(@NonNull com.google.android.material.slider.Slider slider) {
                apply((int) slider.getValue());
            }
        });

        ui.lock.setChecked(app().session.locked());
        ui.lock.setOnClickListener(v -> {
            boolean wanted = ui.lock.isChecked();
            if (wanted && BiometricManager.from(requireContext()).canAuthenticate(MainActivity.LOCK_METHODS)
                    != BiometricManager.BIOMETRIC_SUCCESS) {
                ui.lock.setChecked(false);
                say(R.string.me_lock_impossible);
                return;
            }
            app().session.setLocked(wanted);
            app().unlocked = true;
        });
        ui.logout.setOnClickListener(v -> main().logOut(0));
    }

    private void apply(int size) {
        if (size != app().session.textSize()) {
            app().session.setTextSize(size);
            requireActivity().recreate();
        }
    }

    private void fill(Models.Profile profile) {
        app().session.profile = profile;
        ui.form.name.setText(profile.displayName);
        Codes.AGE.fillMenu(ui.form.age, profile.ageBand);
        Codes.GOVERNORATE.fillMenu(ui.form.governorate, profile.governorate);
        Codes.LANGUAGE.fillMenu(ui.form.language, profile.preferredLanguage);
        ui.save.setEnabled(true);
    }

    private void save() {
        Models.ProfileUpdate update = new Models.ProfileUpdate();
        update.displayName = String.valueOf(ui.form.name.getText()).trim();
        update.ageBand = Codes.chosen(ui.form.age);
        update.governorate = Codes.chosen(ui.form.governorate);
        update.preferredLanguage = Codes.chosen(ui.form.language);
        run(app().api.updateProfile(update), profile -> {
            app().session.profile = profile;
            say(R.string.saved);
        });
    }
}
