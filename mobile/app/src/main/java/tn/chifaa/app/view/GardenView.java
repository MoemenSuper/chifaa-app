package tn.chifaa.app.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import androidx.core.content.res.ResourcesCompat;
import java.util.ArrayList;
import java.util.List;
import tn.chifaa.app.Dates;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;

/**
 * The latest check-ins as a row of flowers. Every flower is the same: what blooms is the moment she took for herself,
 * not how she felt. Each side effect is one leaf, from the ground up, so that a harder day is easy to see.
 */
public class GardenView extends View {
    private static final int MOST = 7;

    private final Paint stem = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint leaf = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint petal = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pollen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint count = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint day = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curve = new Path();
    private final List<Models.Checkin> shown = new ArrayList<>();
    private ValueAnimator animator;
    /** 0: bare ground. 1: everything has grown. */
    private float grown = 1;

    public GardenView(Context context, AttributeSet attrs) {
        super(context, attrs);
        stem.setColor(context.getColor(R.color.leaf));
        stem.setStyle(Paint.Style.STROKE);
        stem.setStrokeWidth(dp(2));
        stem.setStrokeCap(Paint.Cap.ROUND);
        leaf.setColor(context.getColor(R.color.leaf));
        petal.setColor(context.getColor(R.color.petal_deep));
        petal.setAlpha(150);
        pollen.setColor(context.getColor(R.color.pollen));
        ground.setColor(context.getColor(R.color.line));
        ground.setStrokeWidth(dp(2));
        text(count, R.font.readex_semibold, 14, R.color.ink);
        text(day, R.font.readex_regular, 12, R.color.ink_soft);
    }

    private void text(Paint paint, int font, int sp, int color) {
        paint.setTypeface(ResourcesCompat.getFont(getContext(), font));
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics()));
        paint.setColor(getContext().getColor(color));
        paint.setTextAlign(Paint.Align.CENTER);
    }

    /** @param newestFirst the list as the API sends it */
    public void setCheckins(List<Models.Checkin> newestFirst) {
        boolean first = shown.isEmpty();
        shown.clear();
        StringBuilder spoken = new StringBuilder(getContext().getString(R.string.health_chart));
        for (Models.Checkin checkin : newestFirst.subList(0, Math.min(MOST, newestFirst.size()))) {
            shown.add(0, checkin);
        }
        for (Models.Checkin checkin : shown) {
            spoken.append(". ").append(getContext().getString(R.string.health_chart_value,
                    Dates.full(getContext(), checkin.checkinDate), checkin.sideEffects.size()));
        }
        setContentDescription(spoken);
        if (first && ValueAnimator.areAnimatorsEnabled()) {
            grow();
        }
        invalidate();
    }

    private void grow() {
        grown = 0;
        animator = ValueAnimator.ofFloat(0, 1).setDuration(900);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            grown = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
            grown = 1;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (shown.isEmpty()) {
            return;
        }
        int most = 1;
        for (Models.Checkin checkin : shown) {
            most = Math.max(most, checkin.sideEffects.size());
        }
        float step = getWidth() / (float) shown.size();
        // Alone on its page, the flower of the day can be larger.
        float radius = Math.min(dp(shown.size() == 1 ? 40 : 21), step * 0.44f);
        float base = getHeight() - day.getTextSize() - dp(14);
        float top = count.getTextSize() + dp(8) + radius;
        // Leaves share the stem between the ground and the flower.
        float gap = Math.min(dp(16), (base - top - radius) / most);
        Path flower = Petals.petal(radius, 1.18f);
        Path leafShape = Petals.petal(Math.min(dp(shown.size() == 1 ? 32 : 25), step * 0.46f), 0.62f);
        boolean rightToLeft = getLayoutDirection() == LAYOUT_DIRECTION_RTL;

        canvas.drawLine(0, base, getWidth(), base, ground);
        for (int i = 0; i < shown.size(); i++) {
            Models.Checkin checkin = shown.get(i);
            // Time flows in the direction of reading.
            float x = step * ((rightToLeft ? shown.size() - 1 - i : i) + 0.5f);
            float head = base - (base - top) * grown;
            curve.reset();
            curve.moveTo(x, base);
            curve.quadTo(x + dp(i % 2 == 0 ? 4 : -4), (base + head) / 2, x, head);
            canvas.drawPath(curve, stem);
            int leaves = Math.round(checkin.sideEffects.size() * grown);
            for (int l = 0; l < leaves; l++) {
                canvas.save();
                canvas.translate(x, base - dp(4) - l * gap);
                canvas.rotate(l % 2 == 0 ? -58 : 58);
                canvas.drawPath(leafShape, leaf);
                canvas.restore();
            }
            Petals.ring(canvas, x, head, flower, RoseView.PETALS, 0, i * 17, petal);
            canvas.drawCircle(x, head, radius * 0.2f, pollen);
            canvas.drawText(String.valueOf(checkin.sideEffects.size()), x, count.getTextSize(), count);
            canvas.drawText(Dates.dayMonth(getContext(), checkin.checkinDate), x, getHeight() - dp(3), day);
        }
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }
}
