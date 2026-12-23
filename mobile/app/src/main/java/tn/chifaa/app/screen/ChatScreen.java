package tn.chifaa.app.screen;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import java.util.ArrayList;
import java.util.List;
import tn.chifaa.app.BaseActivity;
import tn.chifaa.app.HelpActivity;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.databinding.ItemMessageDistressBinding;
import tn.chifaa.app.databinding.ItemMessageReplyBinding;
import tn.chifaa.app.databinding.ItemMessageUserBinding;
import tn.chifaa.app.databinding.ScreenChatBinding;
import tn.chifaa.app.view.TileDrawable;

/** M5. Conversation with the companion. */
public class ChatScreen extends Screen {
    private static final String SESSION = "session";
    private static final int USER = 0;
    private static final int REPLY = 1;
    private static final int DISTRESS = 2;

    private final List<Models.Message> messages = new ArrayList<>();
    private final Messages adapter = new Messages();
    private ScreenChatBinding ui;
    private String session;

    public ChatScreen() {
        super(R.layout.screen_chat);
    }

    static ChatScreen of(String session) {
        return with(new ChatScreen(), SESSION, session);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        ui = ScreenChatBinding.bind(view);
        BaseActivity.avoidBars(ui.content, true, false);
        LinearLayoutManager layout = new LinearLayoutManager(requireContext());
        layout.setStackFromEnd(true);
        ui.list.setLayoutManager(layout);
        ui.list.setAdapter(adapter);
        ui.help.setOnClickListener(v -> main().openHelp());
        ui.history.setOnClickListener(v -> main().open(new ChatHistoryScreen()));
        ui.send.setOnClickListener(v -> send(String.valueOf(ui.input.getText())));

        if (session == null) {
            session = state != null ? state.getString(SESSION) : argument(SESSION);
        }
        visible(ui.flower, false);
        if (!messages.isEmpty()) {
            visible(ui.flower, messages.size() == 1);
            return; // Back from a sheet: the conversation is still there.
        }
        if (session == null) {
            Models.Message welcome = new Models.Message();
            welcome.messageText = getString(R.string.chat_welcome);
            welcome.kind = "WELCOME";
            add(welcome);
        } else {
            run(app().api.messages(session), this::restore);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        state.putString(SESSION, session);
    }

    @android.annotation.SuppressLint("NotifyDataSetChanged")
    private void restore(List<Models.Message> past) {
        boolean distress = false;
        for (Models.Message message : past) {
            message.kind = distress ? "DISTRESS" : message.contentId != null ? "ANSWER" : "PAST";
            distress = message.distressFlag;
            messages.add(message);
        }
        adapter.notifyDataSetChanged();
        ui.list.scrollToPosition(messages.size() - 1);
    }

    private void send(String text) {
        if (text.isBlank()) {
            return;
        }
        ui.send.setEnabled(false);
        Models.Message mine = new Models.Message();
        mine.senderRole = "User";
        mine.messageText = text.trim();
        add(mine);
        ui.input.setText("");
        run(app().api.ask(new Models.Question(session, mine.messageText)), exchange -> {
            ui.send.setEnabled(true);
            session = exchange.sessionId;
            exchange.reply.kind = exchange.kind;
            exchange.reply.contentTitle = exchange.contentTitle;
            add(exchange.reply);
        }, (code, message) -> {
            // The text goes back to the field, so that nothing has to be typed again.
            ui.send.setEnabled(true);
            int position = messages.indexOf(mine);
            messages.remove(position);
            adapter.notifyItemRemoved(position);
            ui.input.setText(mine.messageText);
            say(message);
        });
    }

    private void add(Models.Message message) {
        messages.add(message);
        visible(ui.flower, messages.size() == 1);
        adapter.notifyItemInserted(messages.size() - 1);
        // An answer longer than the screen is shown from its first line.
        ((LinearLayoutManager) ui.list.getLayoutManager()).scrollToPositionWithOffset(messages.size() - 1, 0);
    }

    private static class Holder extends RecyclerView.ViewHolder {
        Holder(View view) {
            super(view);
        }
    }

    private class Messages extends RecyclerView.Adapter<Holder> {

        @Override
        public int getItemCount() {
            return messages.size();
        }

        @Override
        public int getItemViewType(int position) {
            Models.Message message = messages.get(position);
            return message.fromUser() ? USER : "DISTRESS".equals(message.kind) ? DISTRESS : REPLY;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            int layout = type == USER ? R.layout.item_message_user
                    : type == DISTRESS ? R.layout.item_message_distress : R.layout.item_message_reply;
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Models.Message message = messages.get(position);
            switch (getItemViewType(position)) {
                case USER -> {
                    ItemMessageUserBinding row = ItemMessageUserBinding.bind(holder.itemView);
                    row.message.setText(message.messageText);
                }
                case DISTRESS -> {
                    ItemMessageDistressBinding row = ItemMessageDistressBinding.bind(holder.itemView);
                    row.message.setText(message.messageText);
                    HelpActivity.show(row.resources, app().cache.help());
                    row.trusted.setOnClickListener(v -> HelpActivity.dial(requireContext(), null));
                    row.directory.setOnClickListener(v -> main().openTab(R.id.nav_directory));
                }
                default -> reply(ItemMessageReplyBinding.bind(holder.itemView), message);
            }
        }

        private void reply(ItemMessageReplyBinding row, Models.Message message) {
            row.message.setText(message.messageText);
            boolean welcome = "WELCOME".equals(message.kind);
            visible(row.suggestions, welcome && messages.size() == 1);
            row.suggestions.removeAllViews();
            if (welcome) {
                for (int suggestion : new int[] {R.string.chat_try_1, R.string.chat_try_2, R.string.chat_try_3}) {
                    String text = getString(suggestion);
                    MaterialButton button = (MaterialButton) getLayoutInflater().inflate(R.layout.item_suggestion, row.suggestions, false);
                    button.setText(text);
                    button.setOnClickListener(v -> send(text));
                    row.suggestions.addView(button);
                }
            }
            visible(row.link, message.contentId != null || "NO_MATCH".equals(message.kind));
            if (message.contentId != null) {
                TileDrawable.show(row.linkTiles, message.topicTag, message.contentId.hashCode(), 36);
                row.linkText.setText(message.contentTitle == null ? getString(R.string.chat_open_sheet) : message.contentTitle);
                row.link.setContentDescription(message.contentTitle == null ? null
                        : getString(R.string.chat_read_sheet, message.contentTitle));
                row.link.setOnClickListener(v -> main().open(SheetScreen.of(message.contentId)));
            } else {
                TileDrawable.show(row.linkTiles, "Rights and aid", 2, 36);
                row.linkText.setText(R.string.chat_open_directory);
                row.link.setContentDescription(null);
                row.link.setOnClickListener(v -> main().openTab(R.id.nav_directory));
            }
            visible(row.rateLabel, !welcome);
            visible(row.rating, !welcome);
            row.rating.setValue(message.userFeedback == null ? 0 : message.userFeedback);
            row.rating.setListener(value -> {
                message.userFeedback = value;
                run(app().api.rate(message.messageId, new Models.Rating(value)), done -> { });
            });
        }
    }
}
