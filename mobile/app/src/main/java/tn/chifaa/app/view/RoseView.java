package tn.chifaa.app.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import tn.chifaa.app.R;

/** The wild rose. Its five petals can be coloured one by one to show a progress from 0 to 5. */
public class RoseView extends View {
    public static final int PETALS = 5;

    private final Path petal = new Path();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pollen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float shown;
    private ValueAnimator animator;

    public RoseView(Context context, AttributeSet attrs) {
        super(context, attrs);
        TypedArray values = context.obtainStyledAttributes(attrs, R.styleable.RoseView);
        shown = values.getInt(R.styleable.RoseView_petals, PETALS);
        values.recycle();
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
        // One petal pointing up, with the small notch of a wild rose at its tip.
        petal.reset();
        petal.moveTo(0, -0.06f * r);
        petal.cubicTo(-0.42f * r, -0.22f * r, -0.68f * r, -0.74f * r, -0.30f * r, -0.93f * r);
        petal.cubicTo(-0.16f * r, -1.00f * r, -0.05f * r, -0.93f * r, 0, -0.83f * r);
        petal.cubicTo(0.05f * r, -0.93f * r, 0.16f * r, -1.00f * r, 0.30f * r, -0.93f * r);
        petal.cubicTo(0.68f * r, -0.74f * r, 0.42f * r, -0.22f * r, 0, -0.06f * r);
        petal.close();
        // White heart, pink edge: that is how the real flower looks.
        fill.setShader(new RadialGradient(0, 0, Math.max(r, 1), new int[] {getContext().getColor(R.color.heart),
                getContext().getColor(R.color.petal), getContext().getColor(R.color.petal_deep)},
                new float[] {0.12f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        outline.setStrokeWidth(Math.max(r * 0.018f, 1.5f));
        pollen.setStrokeWidth(Math.max(r * 0.014f, 1f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float r = Math.min(getWidth(), getHeight()) / 2f;
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        for (int i = 0; i < PETALS; i++) {
            float open = Math.max(0, Math.min(1, shown - i));
            canvas.save();
            canvas.rotate(i * 72f);
            canvas.drawPath(petal, outline);
            if (open > 0) {
                canvas.scale(open, open);
                canvas.drawPath(petal, fill);
                canvas.drawPath(petal, outline);
            }
            canvas.restore();
        }
        if (shown < 0.5f) {
            return;
        }
        for (int i = 0; i < 18; i++) {
            double angle = Math.toRadians(i * 20);
            float length = r * (i % 2 == 0 ? 0.25f : 0.19f);
            float x = (float) Math.cos(angle) * length;
            float y = (float) Math.sin(angle) * length;
            canvas.drawLine(x * 0.3f, y * 0.3f, x, y, pollen);
            canvas.drawCircle(x, y, r * 0.022f, pollen);
        }
        canvas.drawCircle(0, 0, r * 0.08f, pollen);
    }
}
