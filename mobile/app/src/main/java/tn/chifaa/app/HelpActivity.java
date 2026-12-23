package tn.chifaa.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import java.util.List;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ActivityHelpBinding;
import tn.chifaa.app.databinding.ItemHelpBinding;

/** Help resources. Reachable without an account, without a network and while the app is locked. */
public class HelpActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ActivityHelpBinding ui = ActivityHelpBinding.inflate(getLayoutInflater());
        setContentView(ui.getRoot());
        avoidBars(ui.getRoot(), true, true);
        new androidx.core.view.WindowInsetsControllerCompat(getWindow(), ui.getRoot()).setAppearanceLightStatusBars(false);
        ui.close.setOnClickListener(v -> finish());
        ui.trusted.setOnClickListener(v -> dial(this, null));
        boolean loggedIn = app().session.token() != null;
        ui.directory.setVisibility(loggedIn ? View.VISIBLE : View.GONE);
        ui.directory.setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class).putExtra(MainActivity.TAB, R.id.nav_directory)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
        });
        show(ui.resources, app().cache.help());
        run(app().api.helpResources(), () -> !isDestroyed(), list -> {
            app().cache.saveHelp(list);
            show(ui.resources, list);
        }, (code, message) -> { });
    }

    /** Also used inside the conversation when a distress word is found. */
    public static void show(ViewGroup parent, List<Models.HelpResource> resources) {
        Context context = parent.getContext();
        boolean arabic = Dates.locale(context).getLanguage().equals("ar");
        parent.removeAllViews();
        for (Models.HelpResource resource : resources) {
            ItemHelpBinding row = ItemHelpBinding.inflate(LayoutInflater.from(context), parent, true);
            String name = arabic ? resource.nameAr : resource.nameFr;
            row.helpName.setText(name);
            row.helpDetail.setText(resource.phone != null ? resource.phone : arabic ? resource.detailAr : resource.detailFr);
            // The numbers are still to be provided by the CHIFAA team: no number, no button.
            row.helpCall.setVisibility(resource.phone == null ? View.GONE : View.VISIBLE);
            row.helpCall.setContentDescription(context.getString(R.string.help_call, name));
            row.helpCall.setOnClickListener(v -> dial(context, resource.phone));
        }
    }

    /** Opens the phone keypad. She presses "call" herself, so no permission is needed. */
    public static void dial(Context context, String phone) {
        Intent intent = new Intent(Intent.ACTION_DIAL, phone == null ? null : Uri.fromParts("tel", phone, null));
        try {
            context.startActivity(intent);
        } catch (android.content.ActivityNotFoundException e) {
            android.widget.Toast.makeText(context, R.string.error_unknown, android.widget.Toast.LENGTH_LONG).show();
        }
    }
}
