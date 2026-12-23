package tn.chifaa.app.screen;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import com.google.android.material.snackbar.Snackbar;
import java.util.function.Consumer;
import retrofit2.Call;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.ChifaaApp;
import tn.chifaa.app.Dates;
import tn.chifaa.app.MainActivity;
import tn.chifaa.app.R;
import tn.chifaa.app.databinding.ItemRowBinding;
import tn.chifaa.app.databinding.ViewHeaderBinding;
import tn.chifaa.app.view.TileDrawable;

/** Common to every page shown inside {@link MainActivity}. */
public abstract class Screen extends Fragment {

    protected Screen(@LayoutRes int layout) {
        super(layout);
    }

    /** Adds one text argument. Arguments survive if Android closes and reopens the app. */
    protected static <T extends Screen> T with(T screen, String key, String value) {
        Bundle arguments = new Bundle();
        arguments.putString(key, value);
        screen.setArguments(arguments);
        return screen;
    }

    protected String argument(String key) {
        return getArguments() == null ? null : getArguments().getString(key);
    }

    protected MainActivity main() {
        return (MainActivity) requireActivity();
    }

    protected ChifaaApp app() {
        return ChifaaApp.of(requireContext());
    }

    protected void header(ViewHeaderBinding header, int title) {
        header.title.setText(title);
        header.back.setOnClickListener(v -> getParentFragmentManager().popBackStack());
    }

    /** "fr" or "ar", the language of the interface. */
    protected String language() {
        return Dates.locale(requireContext()).getLanguage().equals("ar") ? "ar" : "fr";
    }

    protected void say(int message) {
        say(getString(message));
    }

    protected void say(@NonNull String message) {
        Snackbar bar = Snackbar.make(requireActivity().findViewById(R.id.screen), message, Snackbar.LENGTH_LONG);
        View tabs = requireActivity().findViewById(R.id.nav);
        if (tabs.isShown()) {
            bar.setAnchorView(tabs);
        }
        bar.show();
    }

    protected <T> void run(Call<T> call, Consumer<T> onSuccess) {
        run(call, onSuccess, (code, message) -> say(message));
    }

    /** Two errors concern every page: the session has ended, or the service consent was withdrawn. */
    protected <T> void run(Call<T> call, Consumer<T> onSuccess, BaseActivity.OnError onError) {
        BaseActivity.run(call, () -> getView() != null && isAdded(), onSuccess, (code, message) -> {
            if (code.equals("invalid_token") || code.equals("login_required")) {
                main().logOut(R.string.session_ended);
            } else if (code.equals("service_consent_required")) {
                getParentFragmentManager().beginTransaction().replace(R.id.screen, new DataScreen()).commit();
            } else {
                onError.failed(code, message);
            }
        });
    }

    /** A small picture in front of a line of a list. */
    protected static void tiles(ItemRowBinding row, String topic, int look) {
        TileDrawable.show(row.rowTiles, topic, look, 36);
        visible(row.rowTiles, true);
    }

    protected static void visible(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
