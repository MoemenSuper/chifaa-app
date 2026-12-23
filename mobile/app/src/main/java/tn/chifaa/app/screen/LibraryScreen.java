package tn.chifaa.app.screen;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import java.util.ArrayList;
import java.util.List;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Codes;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ItemSheetBinding;
import tn.chifaa.app.databinding.ScreenLibraryBinding;
import tn.chifaa.app.view.TileDrawable;

/** M4. Library. Without a network, only the sheets already read are listed. */
public class LibraryScreen extends Screen {
    private static final long TYPING_PAUSE_MS = 350;
    private static final float LARGE_TEXT = 1.25f;

    private ScreenLibraryBinding ui;
    private Rows<Models.SheetSummary> rows;
    private String language;
    private String topic;
    private int lastRequest;
    private final Runnable search = this::load;

    public LibraryScreen() {
        super(R.layout.screen_library);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenLibraryBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        rows = new Rows<>(R.layout.item_sheet, (line, sheet) -> {
            ItemSheetBinding row = ItemSheetBinding.bind(line);
            row.sheetTopic.setText(Codes.TOPIC.label(requireContext(), sheet.topic));
            row.sheetTitle.setText(sheet.title);
            TileDrawable.show(row.sheetTiles, sheet.topic, sheet.look(), 82);
            line.setOnClickListener(v -> main().open(SheetScreen.of(sheet.contentId)));
        });
        // Two columns of tiles, or one when the text is large: a title cut in ten lines is no longer readable.
        boolean largeText = getResources().getConfiguration().fontScale > LARGE_TEXT;
        ui.list.setLayoutManager(new GridLayoutManager(requireContext(), largeText ? 1 : 2));
        ui.list.setAdapter(rows);
        if (language == null) {
            language = language().equals("ar") ? "MSA" : "French";
        }
        for (String code : new String[] {"French", "MSA", "Darija"}) {
            Codes.addChip(ui.languages, code, Codes.LANGUAGE.label(requireContext(), code), code.equals(language))
                    .setOnClickListener(v -> {
                        language = code;
                        load();
                    });
        }
        Codes.addChip(ui.topics, null, getString(R.string.library_all), topic == null).setOnClickListener(v -> {
            topic = null;
            load();
        });
        for (String code : Codes.TOPIC.codes(requireContext())) {
            Codes.addChip(ui.topics, code, Codes.TOPIC.label(requireContext(), code), code.equals(topic)).setOnClickListener(v -> {
                topic = code;
                load();
            });
        }
        ui.search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                // Wait until she stops typing instead of asking the server at each letter.
                ui.getRoot().removeCallbacks(search);
                ui.getRoot().postDelayed(search, TYPING_PAUSE_MS);
            }
        });
        load();
    }

    private void load() {
        if (getView() == null) {
            return;
        }
        int request = ++lastRequest;
        String text = String.valueOf(ui.search.getText()).trim();
        if (rows.getItemCount() == 0) {
            ui.state.loading();
        }
        run(app().api.sheets(language, topic, text.isEmpty() ? null : text), sheets -> {
            // A slow answer to an old search must not replace the current one.
            if (request == lastRequest) {
                visible(ui.offline, false);
                show(sheets, R.string.library_empty);
            }
        }, (code, message) -> {
            if (request != lastRequest) {
                return;
            }
            if (message != R.string.error_offline) {
                show(new ArrayList<>(), message);
                return;
            }
            List<Models.SheetSummary> saved = new ArrayList<>();
            for (Models.SheetSummary sheet : app().cache.sheets()) {
                boolean matches = text.isEmpty() || sheet.title.toLowerCase().contains(text.toLowerCase());
                if (sheet.language.equals(language) && (topic == null || topic.equals(sheet.topic)) && matches) {
                    saved.add(sheet);
                }
            }
            ui.offline.setText(R.string.offline_notice);
            visible(ui.offline, true);
            show(saved, R.string.library_empty_offline);
        });
    }

    private void show(List<Models.SheetSummary> sheets, int ifEmpty) {
        rows.show(sheets);
        if (sheets.isEmpty()) {
            ui.state.error(ifEmpty, ifEmpty == R.string.library_empty ? null : this::load);
        } else {
            ui.state.hide();
        }
    }
}
