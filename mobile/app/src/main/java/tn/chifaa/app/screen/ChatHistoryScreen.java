package tn.chifaa.app.screen;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.Dates;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ItemRowBinding;
import tn.chifaa.app.databinding.ScreenListBinding;

/** M5. Past conversations. */
public class ChatHistoryScreen extends Screen {
    private ScreenListBinding ui;
    private Rows<Models.ChatSession> rows;

    public ChatHistoryScreen() {
        super(R.layout.screen_list);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenListBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        header(ui.header, R.string.chat_history);
        rows = new Rows<>(R.layout.item_row, (line, session) -> {
            ItemRowBinding row = ItemRowBinding.bind(line);
            row.rowTitle.setText(session.firstMessage);
            row.rowText.setText(Dates.full(requireContext(), session.startedAt));
            line.setOnClickListener(v -> main().open(ChatScreen.of(session.sessionId)));
        });
        ui.list.setAdapter(rows);
        load();
    }

    private void load() {
        ui.state.loading();
        run(app().api.sessions(), sessions -> {
            rows.show(sessions);
            if (sessions.isEmpty()) {
                ui.state.empty(R.string.chat_empty_history);
            } else {
                ui.state.hide();
            }
        }, (code, message) -> ui.state.error(message, this::load));
    }
}
