package tn.chifaa.app.view;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import java.util.function.IntConsumer;
import tn.chifaa.app.R;

/** A rating from 1 to 5 given with petals instead of stars. */
public class PetalRating extends LinearLayout {
    private int value;
    private IntConsumer listener = v -> { };

    public PetalRating(Context context, AttributeSet attrs) {
        super(context, attrs);
        int size = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 48, getResources().getDisplayMetrics());
        TypedValue ripple = new TypedValue();
        context.getTheme().resolveAttribute(androidx.appcompat.R.attr.selectableItemBackgroundBorderless, ripple, true);
        for (int i = 1; i <= RoseView.PETALS; i++) {
            int rating = i;
            ImageButton petal = new ImageButton(context);
            petal.setImageResource(R.drawable.petal_choice);
            petal.setBackgroundResource(ripple.resourceId);
            petal.setContentDescription(context.getString(R.string.chat_rate_value, i));
            petal.setOnClickListener(v -> {
                setValue(rating);
                listener.accept(rating);
            });
            addView(petal, new LayoutParams(size, size));
        }
    }

    public void setListener(IntConsumer listener) {
        this.listener = listener;
    }

    public int getValue() {
        return value;
    }

    public void setValue(int value) {
        this.value = value;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).setActivated(i < value);
            getChildAt(i).setSelected(i == value - 1);
        }
    }
}
