package tn.chifaa.app.screen;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Codes;
import tn.chifaa.app.Dates;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ScreenSheetBinding;
import tn.chifaa.app.view.TileDrawable;

/** M4. One sheet. Once read, it stays available without a network until it expires. */
public class SheetScreen extends Screen {
    private static final String ID = "id";
    private ScreenSheetBinding ui;

    public SheetScreen() {
        super(R.layout.screen_sheet);
    }

    static SheetScreen of(String id) {
        return with(new SheetScreen(), ID, id);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenSheetBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        ui.back.setOnClickListener(v -> getParentFragmentManager().popBackStack());
        load();
    }

    private void load() {
        Models.Sheet saved = app().cache.sheet(argument(ID));
        if (saved != null) {
            show(saved);
        } else {
            ui.state.loading();
        }
        run(app().api.sheet(argument(ID)), sheet -> {
            app().cache.saveSheet(sheet);
            show(sheet);
        }, (code, message) -> {
            if (code.equals("not_found")) {
                app().cache.forgetSheet(argument(ID));
                visible(ui.body, false);
                ui.state.empty(R.string.library_empty);
            } else if (saved == null) {
                ui.state.error(message, this::load);
            }
        });
    }

    private void show(Models.Sheet sheet) {
        ui.state.hide();
        visible(ui.body, true);
        TileDrawable.show(ui.tiles, sheet.topic, sheet.look(), 112);
        ui.title.setText(sheet.title);
        ui.topic.setText(Codes.TOPIC.label(requireContext(), sheet.topic));
        visible(ui.fictional, sheet.isFictional);
        ui.text.setText(sheet.contentText);
        String evidence = sheet.evidenceLevel == null ? "–" : Codes.EVIDENCE.label(requireContext(), sheet.evidenceLevel);
        ui.details.setText(String.join("\n",
                line(R.string.sheet_source, sheet.sourceReference),
                line(R.string.sheet_review, Dates.full(requireContext(), sheet.reviewDate)),
                line(R.string.sheet_evidence, evidence),
                line(R.string.sheet_version, sheet.contentVersion)));
    }

    private String line(int label, String value) {
        return getString(R.string.label_value, getString(label), value);
    }
}
