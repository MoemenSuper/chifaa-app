package tn.chifaa.app.screen;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Codes;
import tn.chifaa.app.Dates;
import tn.chifaa.app.HelpActivity;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ItemServiceBinding;
import tn.chifaa.app.databinding.ScreenDirectoryBinding;
import tn.chifaa.app.databinding.SheetServiceBinding;
import tn.chifaa.app.view.TileDrawable;

/** M6. Directory. The whole list is kept on the phone, so the filters work without a network. */
public class DirectoryScreen extends Screen {
    /** A service wears the tiles of the matching topic of the library. */
    private static final Map<String, String> PATTERNS = Map.of(
            "Oncology", "Treatments", "Psychological", "Emotional support", "Legal", "Rights and aid",
            "Fertility", "Fertility", "Financial", "Rights and aid", "Peer support", "Emotional support",
            "Prosthesis and wigs", "Body image", "Transport", "Daily life", "CNAM assistance", "Rights and aid");

    private ScreenDirectoryBinding ui;
    private Rows<Models.Organisation> rows;
    private List<Models.Organisation> all = new ArrayList<>();
    private String governorate;
    private String type;

    public DirectoryScreen() {
        super(R.layout.screen_directory);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenDirectoryBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        rows = new Rows<>(R.layout.item_service, this::fill);
        ui.list.setAdapter(rows);

        List<String> places = new ArrayList<>(Codes.GOVERNORATE.labels(requireContext()));
        places.add(0, getString(R.string.directory_everywhere));
        ui.governorate.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, places));
        ui.governorate.setText(governorate == null ? places.get(0) : Codes.GOVERNORATE.label(requireContext(), governorate), false);
        ui.governorate.setOnItemClickListener((parent, v, position, id) -> {
            governorate = position == 0 ? null : Codes.GOVERNORATE.codes(requireContext()).get(position - 1);
            filter();
        });
        Codes.addChip(ui.types, null, getString(R.string.library_all), type == null).setOnClickListener(v -> {
            type = null;
            filter();
        });
        for (String code : Codes.SERVICE.codes(requireContext())) {
            Codes.addChip(ui.types, code, Codes.SERVICE.label(requireContext(), code), code.equals(type)).setOnClickListener(v -> {
                type = code;
                filter();
            });
        }
        all = app().cache.directory();
        load();
    }

    private void load() {
        if (all.isEmpty()) {
            ui.state.loading();
        } else {
            filter();
        }
        run(app().api.organisations(), list -> {
            app().cache.saveDirectory(list);
            all = list;
            visible(ui.offline, false);
            filter();
        }, (code, message) -> {
            if (all.isEmpty()) {
                ui.state.error(message, this::load);
            } else {
                ui.offline.setText(R.string.offline_directory);
                visible(ui.offline, true);
            }
        });
    }

    private void filter() {
        List<Models.Organisation> kept = new ArrayList<>();
        for (Models.Organisation service : all) {
            if ((governorate == null || governorate.equals(service.governorate)) && (type == null || type.equals(service.serviceType))) {
                kept.add(service);
            }
        }
        rows.show(kept);
        if (kept.isEmpty()) {
            ui.state.empty(R.string.directory_empty);
        } else {
            ui.state.hide();
        }
    }

    private void fill(View line, Models.Organisation service) {
        ItemServiceBinding row = ItemServiceBinding.bind(line);
        TileDrawable.show(row.serviceTiles, PATTERNS.get(service.serviceType), service.orgId.hashCode(), 32);
        row.serviceName.setText(service.orgName);
        row.serviceText.setText(getString(R.string.two_parts, Codes.SERVICE.label(requireContext(), service.serviceType),
                Codes.GOVERNORATE.label(requireContext(), service.governorate)));
        visible(row.serviceCall, service.contactPhone != null);
        row.serviceCall.setContentDescription(getString(R.string.directory_call_name, service.orgName));
        row.serviceCall.setOnClickListener(v -> HelpActivity.dial(requireContext(), service.contactPhone));
        line.setOnClickListener(v -> details(service));
    }

    private void details(Models.Organisation service) {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        SheetServiceBinding page = SheetServiceBinding.inflate(getLayoutInflater());
        TileDrawable.show(page.tiles, PATTERNS.get(service.serviceType), service.orgId.hashCode(), 56);
        page.name.setText(service.orgName);
        page.type.setText(getString(R.string.two_parts, Codes.SERVICE.label(requireContext(), service.serviceType),
                Codes.GOVERNORATE.label(requireContext(), service.governorate)));
        List<String> lines = new ArrayList<>();
        if (service.address != null) {
            lines.add(line(R.string.directory_address, service.address));
        }
        if (service.contactPhone != null) {
            lines.add(line(R.string.directory_phone, service.contactPhone));
        }
        lines.add(line(R.string.directory_languages, Codes.LANGUAGE.labels(requireContext(), service.serviceLanguages)));
        if (service.cost != null) {
            lines.add(line(R.string.directory_cost, Codes.COST.label(requireContext(), service.cost)));
        }
        page.details.setText(String.join("\n", lines));
        page.verified.setText(getString(R.string.directory_verified, Dates.full(requireContext(), service.verifiedDate)));
        visible(page.call, service.contactPhone != null);
        page.call.setOnClickListener(v -> HelpActivity.dial(requireContext(), service.contactPhone));
        dialog.setContentView(page.getRoot());
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        dialog.show();
    }

    /** The two invisible signs keep the order of "9, rue..." and "+216..." inside an Arabic line. */
    private String line(int label, String value) {
        return getString(R.string.label_value, getString(label), "\u2068" + value + "\u2069");
    }
}
