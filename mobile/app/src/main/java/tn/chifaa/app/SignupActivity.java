package tn.chifaa.app;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.View;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.snackbar.Snackbar;
import java.util.ArrayDeque;
import java.util.Deque;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ActivitySignupBinding;
import tn.chifaa.app.databinding.StepChoiceBinding;
import tn.chifaa.app.databinding.StepPhoneBinding;
import tn.chifaa.app.databinding.StepProfileBinding;
import tn.chifaa.app.databinding.StepWelcomeBinding;

/** M1. Sign-up and login, one question per page. Nothing is sent before the last page. */
public class SignupActivity extends BaseActivity {

    /** petals: how many are already coloured when the page opens. -1 hides the progress. */
    enum Step {
        WELCOME(-1), AGE(0), MINOR(-1), SERVICE(1), SERVICE_NEEDED(-1), HEALTH(2), SURVEY(3), PHONE(4), CODE(4), PROFILE(4);

        final int petals;

        Step(int petals) {
            this.petals = petals;
        }
    }

    /** Survives a rotation of the screen. */
    public static class State extends ViewModel {
        final Deque<Step> path = new ArrayDeque<>();
        final Models.Registration answers = new Models.Registration();
        boolean login;
        String phone;
        String code;
        /** Set once a new number is verified. */
        String signupToken;
    }

    private ActivitySignupBinding ui;
    private State state;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (AppCompatDelegate.getApplicationLocales().isEmpty()) {
            // First start: Arabic if the phone is in Arabic, French for every other language.
            // Set explicitly so that dates, digits and the screen reader follow the texts.
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(
                    Dates.locale(this).getLanguage().equals("ar") ? "ar-TN" : "fr"));
        }
        ui = ActivitySignupBinding.inflate(getLayoutInflater());
        setContentView(ui.getRoot());
        avoidBars(ui.getRoot(), true, true);
        state = new ViewModelProvider(this).get(State.class);
        if (state.path.isEmpty()) {
            state.path.push(Step.WELCOME);
        }
        OnBackPressedCallback back = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (state.path.size() == 1) {
                    finish();
                    return;
                }
                state.path.pop();
                show();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, back);
        ui.back.setOnClickListener(v -> back.handleOnBackPressed());
        show();
    }

    private void go(Step next) {
        state.path.push(next);
        show();
    }

    private void show() {
        Step step = state.path.element();
        ui.step.removeAllViews();
        ui.top.setVisibility(step == Step.WELCOME ? View.GONE : View.VISIBLE);
        ui.getRoot().setBackgroundResource(step == Step.WELCOME ? R.color.petal : R.color.paper);
        boolean progress = step.petals >= 0 && !state.login;
        ui.rose.setVisibility(progress ? View.VISIBLE : View.GONE);
        ui.progress.setText(progress ? getString(R.string.step_progress, step.petals + 1) : "");
        if (progress) {
            ui.rose.setPetals(step.petals);
            // The last page is a long form: the flower moves down to leave it the room.
            ui.rose.setTranslationY(step == Step.PROFILE ? getResources().getDimension(R.dimen.signup_rose) * 0.7f : 0);
        }
        switch (step) {
            case WELCOME -> welcome();
            case AGE -> choice(R.string.age_title, R.string.age_text, false, R.string.age_yes, () -> {
                state.answers.ageConfirmed = true;
                go(Step.SERVICE);
            }, R.string.age_no, () -> go(Step.MINOR));
            case MINOR -> choice(R.string.minor_title, R.string.minor_text, false, R.string.minor_help,
                    () -> startActivity(new Intent(this, HelpActivity.class)), R.string.back, this::restart);
            case SERVICE -> choice(R.string.consent_service_title, R.string.consent_service_text, true, R.string.accept, () -> {
                state.answers.serviceConsent = true;
                go(Step.HEALTH);
            }, R.string.refuse, () -> {
                state.answers.serviceConsent = false;
                go(Step.SERVICE_NEEDED);
            });
            case SERVICE_NEEDED -> choice(R.string.consent_service_title, R.string.consent_service_needed, false, R.string.back,
                    () -> getOnBackPressedDispatcher().onBackPressed(), R.string.close, this::finish);
            case HEALTH -> choice(R.string.consent_health_title, R.string.consent_health_text, true, R.string.accept,
                    () -> health(true), R.string.refuse, () -> health(false));
            case SURVEY -> choice(R.string.consent_survey_title, R.string.consent_survey_text, true, R.string.accept,
                    () -> survey(true), R.string.refuse, () -> survey(false));
            case PHONE -> phone();
            case CODE -> code();
            case PROFILE -> profile();
        }
    }

    private void restart() {
        state.path.clear();
        state.path.push(Step.WELCOME);
        show();
    }

    private void health(boolean accepted) {
        state.answers.healthConsent = accepted;
        go(Step.SURVEY);
    }

    private void survey(boolean accepted) {
        state.answers.surveyConsent = accepted;
        // The number is already verified when she came through "I already have an account" with a new number.
        go(state.signupToken == null ? Step.PHONE : Step.PROFILE);
    }

    private void welcome() {
        StepWelcomeBinding page = StepWelcomeBinding.inflate(getLayoutInflater(), ui.step, true);
        boolean arabic = Dates.locale(this).getLanguage().equals("ar");
        page.language.setText(arabic ? "Français" : "العربية");
        page.language.setOnClickListener(v -> AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(arabic ? "fr" : "ar-TN")));
        page.start.setOnClickListener(v -> {
            state.login = false;
            go(Step.AGE);
        });
        page.login.setOnClickListener(v -> {
            state.login = true;
            go(Step.PHONE);
        });
    }

    /** Both answers have the same size and are equally easy to reach: refusing must not be harder than accepting. */
    private void choice(int title, int text, boolean revocable, int yes, Runnable onYes, int no, Runnable onNo) {
        StepChoiceBinding page = StepChoiceBinding.inflate(getLayoutInflater(), ui.step, true);
        page.title.setText(title);
        page.text.setText(text);
        page.note.setVisibility(revocable ? View.VISIBLE : View.GONE);
        page.yes.setText(yes);
        page.yes.setOnClickListener(v -> onYes.run());
        page.no.setText(no);
        page.no.setOnClickListener(v -> onNo.run());
    }

    private void phone() {
        StepPhoneBinding page = StepPhoneBinding.inflate(getLayoutInflater(), ui.step, true);
        page.again.setVisibility(View.GONE);
        page.input.setText(state.phone);
        page.send.setOnClickListener(v -> {
            String phone = String.valueOf(page.input.getText()).trim();
            page.send.setEnabled(false);
            run(app().api.sendCode(new Models.Phone(phone, null)), () -> !isDestroyed(), sent -> {
                state.phone = phone;
                state.code = sent.code;
                go(Step.CODE);
            }, (code, message) -> {
                page.send.setEnabled(true);
                page.inputBox.setError(getString(message));
            });
        });
    }

    private void code() {
        StepPhoneBinding page = StepPhoneBinding.inflate(getLayoutInflater(), ui.step, true);
        page.title.setText(R.string.code_title);
        page.text.setText(state.phone);
        page.text.setTextDirection(View.TEXT_DIRECTION_LTR);
        page.inputBox.setHint(getString(R.string.code_hint));
        page.input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(6)});
        page.input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        page.input.setAutofillHints("smsOTPCode");
        // No SMS is sent in this project: the code is shown here instead.
        page.demo.setText(getString(R.string.code_sms, state.code));
        page.demo.setTextAppearance(R.style.Text_Label);
        page.demo.setBackgroundResource(R.drawable.panel_petal);
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        page.demo.setPadding(padding, padding, padding, padding);
        page.send.setText(R.string.verify);
        page.send.setOnClickListener(v -> {
            page.send.setEnabled(false);
            run(app().api.verify(new Models.Phone(state.phone, String.valueOf(page.input.getText()))), () -> !isDestroyed(),
                    verified -> {
                        if (verified.token != null) {
                            enter(verified.token);
                            return;
                        }
                        state.signupToken = verified.signupToken;
                        // The code works only once, so "back" must not return to this page.
                        state.path.pop();
                        state.path.pop();
                        boolean consentsMissing = state.login;
                        state.login = false;
                        go(consentsMissing ? Step.AGE : Step.PROFILE);
                    }, (code, message) -> {
                        page.send.setEnabled(true);
                        page.inputBox.setError(getString(message));
                    });
        });
        page.again.setOnClickListener(v -> run(app().api.sendCode(new Models.Phone(state.phone, null)), () -> !isDestroyed(), sent -> {
            state.code = sent.code;
            page.demo.setText(getString(R.string.code_sms, state.code));
        }, (code, message) -> page.inputBox.setError(getString(message))));
    }

    private void profile() {
        StepProfileBinding page = StepProfileBinding.inflate(getLayoutInflater(), ui.step, true);
        Models.Registration answers = state.answers;
        Codes.AGE.fillMenu(page.form.age, answers.ageBand);
        Codes.GOVERNORATE.fillMenu(page.form.governorate, answers.governorate);
        Codes.LANGUAGE.fillMenu(page.form.language, answers.preferredLanguage);
        page.create.setOnClickListener(v -> {
            answers.signupToken = state.signupToken;
            answers.displayName = String.valueOf(page.form.name.getText()).trim();
            answers.ageBand = Codes.chosen(page.form.age);
            answers.governorate = Codes.chosen(page.form.governorate);
            answers.preferredLanguage = Codes.chosen(page.form.language);
            page.form.ageBox.setError(answers.ageBand == null ? getString(R.string.error_choose) : null);
            page.form.governorateBox.setError(answers.governorate == null ? getString(R.string.error_choose) : null);
            page.form.languageBox.setError(answers.preferredLanguage == null ? getString(R.string.error_choose) : null);
            if (answers.ageBand == null || answers.governorate == null || answers.preferredLanguage == null) {
                return;
            }
            page.create.setEnabled(false);
            run(app().api.register(answers), () -> !isDestroyed(), registered -> {
                ui.rose.setPetals(5);
                enter(registered.token);
            }, (code, message) -> {
                page.create.setEnabled(true);
                Snackbar.make(ui.getRoot(), message, Snackbar.LENGTH_LONG).show();
                if (code.equals("invalid_token")) {
                    // The verified number is valid for 30 minutes only.
                    state.signupToken = null;
                    go(Step.PHONE);
                }
            });
        });
    }

    private void enter(String token) {
        app().session.open(token);
        app().unlocked = true;
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
