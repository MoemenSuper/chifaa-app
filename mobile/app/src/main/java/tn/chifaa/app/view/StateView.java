package tn.chifaa.app.view;

import android.content.Context;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import tn.chifaa.app.R;
import tn.chifaa.app.databinding.ViewStateBinding;

/** What a page shows while it waits, when it is empty, and when something failed. */
public class StateView extends LinearLayout {
    private final ViewStateBinding ui;

    public StateView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        int padding = getResources().getDimensionPixelSize(R.dimen.state_padding);
        setPadding(padding, padding, padding, padding);
        ui = ViewStateBinding.inflate(LayoutInflater.from(context), this);
        setVisibility(GONE);
    }

    public void loading() {
        show(R.string.loading, null);
        ui.stateRose.setVisibility(VISIBLE);
        ui.stateRose.startWaiting();
    }

    public void empty(int message) {
        show(message, null);
    }

    public void error(int message, Runnable retry) {
        show(message, retry);
    }

    public void hide() {
        ui.stateRose.stop();
        setVisibility(GONE);
    }

    private void show(int message, Runnable retry) {
        ui.stateRose.stop();
        ui.stateRose.setVisibility(GONE);
        ui.stateText.setText(message);
        ui.stateRetry.setVisibility(retry == null ? View.GONE : View.VISIBLE);
        ui.stateRetry.setOnClickListener(v -> retry.run());
        setVisibility(VISIBLE);
    }
}
