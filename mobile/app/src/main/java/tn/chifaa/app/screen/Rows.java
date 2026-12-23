package tn.chifaa.app.screen;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** A list where every line looks the same. "fill" puts one item into one line. */
class Rows<T> extends RecyclerView.Adapter<Rows.Holder> {
    static class Holder extends RecyclerView.ViewHolder {
        Holder(View view) {
            super(view);
        }
    }

    private final int layout;
    private final BiConsumer<View, T> fill;
    private List<T> items = new ArrayList<>();

    Rows(@LayoutRes int layout, BiConsumer<View, T> fill) {
        this.layout = layout;
        this.fill = fill;
    }

    @android.annotation.SuppressLint("NotifyDataSetChanged")
    void show(List<T> items) {
        this.items = items;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        fill.accept(holder.itemView, items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }
}
