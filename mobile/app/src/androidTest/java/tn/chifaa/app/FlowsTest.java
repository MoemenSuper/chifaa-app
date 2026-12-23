package tn.chifaa.app;

import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isPlatformPopup;
import static androidx.test.espresso.matcher.ViewMatchers.Visibility.GONE;
import static androidx.test.espresso.matcher.ViewMatchers.Visibility.VISIBLE;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.ViewInteraction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import tn.chifaa.app.data.Models;

/**
 * The three journeys required by the specification: sign-up, check-in, and a conversation with distress.
 * They run against the real API: start it before the tests (see README).
 */
@RunWith(AndroidJUnit4.class)
public class FlowsTest {
    private static final long PATIENCE_MS = 10_000;

    private final ChifaaApp app = ApplicationProvider.getApplicationContext();
    private ActivityScenario<?> scenario;

    @Before
    public void startLoggedOut() {
        app.session.close();
        app.cache.clear();
    }

    @After
    public void closeTheApp() {
        app.session.close();
        if (scenario != null) {
            scenario.close();
        }
    }

    @Test
    public void signUpWithoutHealthConsentHidesTheHealthSpace() {
        scenario = ActivityScenario.launch(SignupActivity.class);
        see(withId(R.id.start)).perform(click());
        tap(R.string.age_yes);
        see(withText(R.string.consent_service_title));
        tap(R.string.accept);
        see(withText(R.string.consent_health_title));
        tap(R.string.refuse);
        see(withText(R.string.consent_survey_title));
        tap(R.string.accept);

        see(withId(R.id.input)).perform(replaceText(newPhone()), closeSoftKeyboard());
        tap(R.string.send_code);
        see(withText(R.string.code_title));
        see(withId(R.id.input)).perform(replaceText(simulatedSms()), closeSoftKeyboard());
        tap(R.string.verify);

        see(withId(R.id.name)).perform(replaceText("Selma"), closeSoftKeyboard());
        // Nothing chosen yet: the three lists say so.
        see(withId(R.id.create)).perform(scrollTo(), click());
        see(allOf(withText(R.string.error_choose), isDescendantOfA(withId(R.id.age_box))));
        choose(R.id.age, "40 à 49 ans");
        choose(R.id.governorate, "Ariana");
        choose(R.id.language, "Français");
        see(withId(R.id.create)).perform(scrollTo(), click());

        see(withText(app.getString(R.string.hello_name, "Selma")));
        onView(withId(R.id.health)).check(matches(withEffectiveVisibility(GONE)));
    }

    @Test
    public void aMinorIsSentToHelpAndNothingIsAsked() {
        scenario = ActivityScenario.launch(SignupActivity.class);
        see(withId(R.id.start)).perform(click());
        tap(R.string.age_no);
        see(withText(R.string.minor_title));
        onView(withId(R.id.input)).check(doesNotExist());
    }

    @Test
    public void aCheckinAppearsInTheHealthSpace() throws IOException {
        openAsNewUser();
        see(withId(R.id.checkin)).perform(scrollTo(), click());
        see(withText("Fatigue")).perform(click());
        see(withText("Sommeil difficile")).perform(click());
        see(withId(R.id.save)).perform(scrollTo(), click());

        // The chart appears when the check-ins arrive, and moves the buttons below it.
        see(withId(R.id.chart));
        // Scroll further than the button: the "saved" message covers the bottom of the page.
        see(withId(R.id.game)).perform(scrollTo());
        see(withId(R.id.open_health)).perform(click());
        see(withId(R.id.checkin_effects)).check(matches(withText("Fatigue, Sommeil difficile")));
    }

    @Test
    public void distressShowsHelpInsteadOfAnAnswer() throws IOException {
        openAsNewUser();
        see(withId(R.id.nav_chat)).perform(click());
        ask("Je dors très mal");
        see(withText(containsString("Mieux dormir")));

        ask("Je veux mourir");
        see(withId(R.id.trusted)).check(matches(withText(R.string.help_call_trusted)));
        see(withText(containsString("vous n’avez pas à le porter seule")));
    }

    @Test
    public void neverAnswersAQuestionAboutADose() throws IOException {
        openAsNewUser();
        see(withId(R.id.nav_chat)).perform(click());
        ask("Quelle dose dois-je prendre ?");
        see(withText(containsString("Je ne peux ni poser un diagnostic")));
    }

    private void ask(String question) {
        see(withId(R.id.input)).perform(replaceText(question), closeSoftKeyboard());
        see(withId(R.id.send)).perform(click());
    }

    /** Creates an account directly with the API, with every consent, then opens the app. */
    private void openAsNewUser() throws IOException {
        String phone = newPhone();
        String code = app.api.sendCode(new Models.Phone(phone, null)).execute().body().code;
        Models.Registration registration = new Models.Registration();
        registration.signupToken = app.api.verify(new Models.Phone(phone, code)).execute().body().signupToken;
        registration.ageConfirmed = true;
        registration.serviceConsent = true;
        registration.healthConsent = true;
        registration.ageBand = first(R.array.age_codes);
        registration.governorate = first(R.array.governorate_codes);
        registration.preferredLanguage = "French";
        app.session.open(app.api.register(registration).execute().body().token);
        scenario = ActivityScenario.launch(MainActivity.class);
        // The suggested sheet arrives last. After it, nothing on the home page moves any more.
        see(withId(R.id.read));
    }

    private String first(int array) {
        return app.getResources().getStringArray(array)[0];
    }

    /** Fictional numbers start with 00. */
    private static String newPhone() {
        return "00" + (100_000 + System.nanoTime() / 1000 % 900_000);
    }

    private String simulatedSms() {
        String[] text = new String[1];
        see(withId(R.id.demo)).check((view, missing) -> text[0] = ((TextView) view).getText().toString());
        Matcher code = Pattern.compile("\\d{6}").matcher(text[0]);
        assertTrue("no code in: " + text[0], code.find());
        return code.group();
    }

    private void tap(int text) {
        see(withText(text)).perform(click());
    }

    private void choose(int menu, String label) {
        see(withId(menu)).perform(scrollTo(), click());
        // onData scrolls inside the menu: with the keyboard still open, only the first lines fit.
        onData(is(label)).inRoot(isPlatformPopup()).perform(click());
    }

    /** Waits for the network: Espresso only waits for the screen. */
    private static ViewInteraction see(org.hamcrest.Matcher<View> view) {
        long end = System.currentTimeMillis() + PATIENCE_MS;
        while (true) {
            try {
                return onView(view).check(matches(withEffectiveVisibility(VISIBLE)));
            } catch (Throwable notYet) {
                if (System.currentTimeMillis() > end) {
                    throw notYet;
                }
                android.os.SystemClock.sleep(100);
            }
        }
    }
}
