package tn.chifaa.app.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import tn.chifaa.app.R;

/** The wild rose, printed in translucent ink. Its five petals can be coloured one by one to show a progress from 0 to 5. */
public class RoseView extends View {
    public static final int PETALS = 5;

    private static final float WIDTH = 1.18f;
    /** The flower leans a little: a rose is never perfectly straight. */
    private static final float TILT = 8;

    private Path petal = new Path();
    private Path veins = new Path();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint vein = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pollen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float shown;
    private ValueAnimator animator;

    public RoseView(Context context, AttributeSet attrs) {
        super(context, attrs);
        TypedArray values = context.obtainStyledAttributes(attrs, R.styleable.RoseView);
        shown = values.getInt(R.styleable.RoseView_petals, PETALS);
        values.recycle();
        fill.setColor(context.getColor(R.color.overprint));
        vein.setStyle(Paint.Style.STROKE);
        vein.setStrokeCap(Paint.Cap.ROUND);
        vein.setColor(context.getColor(R.color.vein));
        outline.setStyle(Paint.Style.STROKE);
        outline.setColor(context.getColor(R.color.petal_deep));
        outline.setStrokeCap(Paint.Cap.ROUND);
        pollen.setColor(context.getColor(R.color.pollen));
        // Decorative unless a screen gives it a description.
        if (getContentDescription() == null) {
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
    }

    /** Opens or closes petals with a short animation. The system "remove animations" setting is respected. */
    public void setPetals(int petals) {
        stop();
        if (!ValueAnimator.areAnimatorsEnabled()) {
            shown = petals;
            invalidate();
            return;
        }
        animate(ValueAnimator.ofFloat(shown, petals).setDuration(500));
    }

    /** Petals open one after the other, for waiting. */
    public void startWaiting() {
        stop();
        if (!ValueAnimator.areAnimatorsEnabled()) {
            shown = PETALS;
            invalidate();
            return;
        }
        ValueAnimator waiting = ValueAnimator.ofFloat(0, PETALS).setDuration(1500);
        waiting.setRepeatCount(ValueAnimator.INFINITE);
        waiting.setRepeatMode(ValueAnimator.REVERSE);
        animate(waiting);
    }

    public void stop() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    private void animate(ValueAnimator next) {
        animator = next;
        next.setInterpolator(new DecelerateInterpolator());
        next.addUpdateListener(a -> {
            shown = (float) a.getAnimatedValue();
            invalidate();
        });
        next.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stop();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float r = Math.min(w, h) / 2f;
        petal = Petals.petal(r * 0.97f, WIDTH);
        veins = Petals.veins(r * 0.97f, WIDTH);
        // Thin on a small flower, and never heavier than the writing on a large one.
        outline.setStrokeWidth(Math.max(Math.min(r * 0.02f, 1.5f * getResources().getDisplayMetrics().density), 2f));
        vein.setStrokeWidth(Math.max(r * 0.008f, 1f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float r = Math.min(getWidth(), getHeight()) / 2f;
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        canvas.rotate(TILT);
        for (int i = 0; i < PETALS; i++) {
            float open = Math.max(0, Math.min(1, shown - i));
            canvas.save();
            canvas.rotate(i * 72f);
            if (open < 1) {
                canvas.drawPath(petal, outline);
            }
            if (open > 0) {
                canvas.scale(open, open);
                canvas.drawPath(petal, fill);
                canvas.drawPath(veins, vein);
            }
            canvas.restore();
        }
        if (shown > 0.5f) {
            Petals.stamens(canvas, 0, 0, r * 0.25f, pollen);
        }
    }
}
