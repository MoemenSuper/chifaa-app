package tn.chifaa.app.screen;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Codes;
import tn.chifaa.app.Dates;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ItemConsentBinding;
import tn.chifaa.app.databinding.ScreenDataBinding;

/** M7. My data: see and change each consent, take a copy, ask for deletion. */
public class DataScreen extends Screen {
    private static final String SERVICE = "Service use";

    private final ActivityResultLauncher<String> saveJson = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"), file -> export("json", file));
    private final ActivityResultLauncher<String> saveCsv = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/csv"), file -> export("csv", file));
    private ScreenDataBinding ui;

    public DataScreen() {
        super(R.layout.screen_data);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenDataBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        header(ui.header, R.string.data_title);
        visible(ui.header.back, getParentFragmentManager().getBackStackEntryCount() > 0);
        // She chooses where the file goes. The app never keeps a copy.
        ui.exportJson.setOnClickListener(v -> saveJson.launch("chifaa.json"));
        ui.exportCsv.setOnClickListener(v -> saveCsv.launch("chifaa.csv"));
        ui.delete.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.data_delete_confirm).setMessage(R.string.data_delete_text)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.data_delete_ask, (dialog, which) ->
                        run(app().api.request(new Models.NewRequest("Deletion request")), done -> loadRequests()))
                .show());
        ui.state.loading();
        loadConsents();
        loadRequests();
    }

    private void loadConsents() {
        run(app().api.consents(), this::show, (code, message) -> ui.state.error(message, this::loadConsents));
    }

    private void show(List<Models.Consent> consents) {
        ui.state.hide();
        ui.consents.removeAllViews();
        for (String purpose : Codes.PURPOSE.codes(requireContext())) {
            Models.Consent active = null;
            for (Models.Consent consent : consents) {
                if (consent.consentPurpose.equals(purpose) && consent.consentStatus.equals("Given")) {
                    active = consent;
                }
            }
            if (purpose.equals(SERVICE)) {
                visible(ui.serviceOff, active == null);
            }
            row(purpose, active);
        }
    }

    private void row(String purpose, Models.Consent active) {
        ItemConsentBinding row = ItemConsentBinding.inflate(getLayoutInflater(), ui.consents, true);
        String name = Codes.PURPOSE.label(requireContext(), purpose);
        row.consentName.setText(name);
        row.consentState.setText(active == null ? getString(R.string.data_not_given)
                : getString(R.string.data_given, Dates.full(requireContext(), active.givenAt)));
        int action = active == null ? R.string.data_give : R.string.data_withdraw;
        row.consentButton.setText(action);
        row.consentButton.setContentDescription(getString(R.string.label_value, getString(action), name));
        row.consentButton.setOnClickListener(v -> {
            if (active == null) {
                give(purpose);
            } else {
                withdraw(active);
            }
        });
    }

    /** The full text is shown again before any agreement. */
    private void give(String purpose) {
        int text = switch (purpose) {
            case SERVICE -> R.string.consent_service_text;
            case "Health data" -> R.string.consent_health_text;
            default -> R.string.consent_survey_text;
        };
        new MaterialAlertDialogBuilder(requireContext()).setTitle(Codes.PURPOSE.label(requireContext(), purpose)).setMessage(text)
                .setNegativeButton(R.string.refuse, null)
                .setPositiveButton(R.string.accept, (dialog, which) ->
                        run(app().api.giveConsent(new Models.ConsentGiven(purpose)), done -> loadConsents()))
                .show();
    }

    private void withdraw(Models.Consent consent) {
        int text = switch (consent.consentPurpose) {
            case SERVICE -> R.string.data_withdraw_service;
            case "Health data" -> R.string.data_withdraw_health;
            default -> R.string.data_withdraw_survey;
        };
        new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.data_withdraw_title).setMessage(text)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.data_withdraw, (dialog, which) ->
                        run(app().api.withdrawConsent(consent.consentId), done -> {
                            loadConsents();
                            loadRequests();
                        }))
                .show();
    }

    private void loadRequests() {
        run(app().api.requests(), requests -> {
            List<String> lines = new ArrayList<>();
            for (Models.DataRequest request : requests) {
                String state = request.closedAt == null
                        ? getString(R.string.data_request_open, Dates.full(requireContext(), request.receivedAt))
                        : getString(R.string.data_request_closed, Dates.full(requireContext(), request.closedAt));
                lines.add(getString(R.string.label_value, Codes.REQUEST.label(requireContext(), request.recordType), state));
            }
            visible(ui.requestsTitle, !lines.isEmpty());
            ui.requests.setText(String.join("\n", lines));
        }, (code, message) -> { });
    }

    private void export(String format, Uri file) {
        if (file == null) {
            return; // She closed the file picker.
        }
        run(app().api.export(format), body -> {
            try (body; OutputStream out = requireContext().getContentResolver().openOutputStream(file)) {
                out.write(body.bytes());
                say(R.string.data_exported);
            } catch (IOException e) {
                say(R.string.error_unknown);
            }
        });
    }
}
