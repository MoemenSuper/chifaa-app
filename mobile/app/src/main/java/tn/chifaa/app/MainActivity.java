package tn.chifaa.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import tn.chifaa.app.databinding.ActivityMainBinding;
import tn.chifaa.app.databinding.ViewLockBinding;
import tn.chifaa.app.screen.ChatScreen;
import tn.chifaa.app.screen.DirectoryScreen;
import tn.chifaa.app.screen.HomeScreen;
import tn.chifaa.app.screen.LibraryScreen;
import tn.chifaa.app.screen.MeScreen;

/** The five tabs and the pages opened from them. */
public class MainActivity extends BaseActivity {
    public static final String TAB = "tab";
    public static final int LOCK_METHODS =
            BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

    private ActivityMainBinding ui;
    private View cover;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (app().session.token() == null) {
            startActivity(new Intent(this, SignupActivity.class));
            finish();
            return;
        }
        ui = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(ui.getRoot());
        // The open tab is printed in two colours: no single tint over it.
        ui.nav.setItemIconTintList(null);
        ui.nav.setOnItemSelectedListener(item -> {
            showTab(item.getItemId());
            return true;
        });
        ui.nav.setOnItemReselectedListener(item -> showTab(item.getItemId()));
        // The keyboard takes the place of the tabs.
        ViewCompat.setOnApplyWindowInsetsListener(ui.getRoot(), (view, insets) -> {
            int keyboard = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            ui.nav.setVisibility(keyboard > 0 ? View.GONE : View.VISIBLE);
            ui.screen.setPadding(0, 0, 0, keyboard);
            ui.statusBar.getLayoutParams().height = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            ui.statusBar.requestLayout();
            return insets;
        });
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (getSupportFragmentManager().getBackStackEntryCount() > 0) {
                    getSupportFragmentManager().popBackStack();
                } else if (ui.nav.getSelectedItemId() != R.id.nav_home) {
                    openTab(R.id.nav_home);
                } else {
                    finish();
                }
            }
        });
        if (state == null) {
            openTab(getIntent().getIntExtra(TAB, R.id.nav_home));
        }
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        openTab(intent.getIntExtra(TAB, R.id.nav_home));
    }

    /** Pages scroll behind the clock and the battery: this band keeps them readable. */
    public void coverStatusBar(boolean cover) {
        ui.statusBar.setVisibility(cover ? View.VISIBLE : View.INVISIBLE);
    }

    public void openTab(int tab) {
        if (ui.nav.getSelectedItemId() == tab) {
            showTab(tab);
        } else {
            ui.nav.setSelectedItemId(tab);
        }
    }

    private void showTab(int tab) {
        Fragment screen;
        if (tab == R.id.nav_chat) {
            screen = new ChatScreen();
        } else if (tab == R.id.nav_library) {
            screen = new LibraryScreen();
        } else if (tab == R.id.nav_directory) {
            screen = new DirectoryScreen();
        } else if (tab == R.id.nav_me) {
            screen = new MeScreen();
        } else {
            screen = new HomeScreen();
        }
        getSupportFragmentManager().popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        getSupportFragmentManager().beginTransaction().replace(R.id.screen, screen).commit();
    }

    /** Opens a page above the current tab. "Back" returns to it. */
    public void open(Fragment page) {
        getSupportFragmentManager().beginTransaction().setReorderingAllowed(true)
                .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out, android.R.anim.fade_in, android.R.anim.fade_out)
                .replace(R.id.screen, page).addToBackStack(null).commit();
    }

    public void openHelp() {
        startActivity(new Intent(this, HelpActivity.class));
    }

    public void logOut(int message) {
        app().session.close();
        app().cache.clear();
        if (message != 0) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        }
        startActivity(new Intent(this, SignupActivity.class));
        finish();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (app().session.token() != null && app().session.locked() && !app().unlocked) {
            cover();
        }
    }

    /** Hides everything until the phone recognises its owner. Help stays reachable. */
    private void cover() {
        if (cover == null) {
            ViewLockBinding lock = ViewLockBinding.inflate(getLayoutInflater());
            lock.unlock.setOnClickListener(v -> askToUnlock());
            lock.lockHelp.setOnClickListener(v -> openHelp());
            cover = lock.getRoot();
            addContentView(cover, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            ui.getRoot().setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        askToUnlock();
    }

    private void askToUnlock() {
        new BiometricPrompt(this, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                app().unlocked = true;
                if (cover != null) {
                    ((ViewGroup) cover.getParent()).removeView(cover);
                    cover = null;
                    ui.getRoot().setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
                }
            }
        }).authenticate(new BiometricPrompt.PromptInfo.Builder().setTitle(getString(R.string.lock_title))
                .setAllowedAuthenticators(LOCK_METHODS).build());
    }
}
