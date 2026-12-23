package tn.chifaa.app.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.PathInterpolator;
import androidx.core.content.res.ResourcesCompat;
import tn.chifaa.app.R;

/**
 * The name of the app, شفاء. It is written with five marks: three dots, one dot and a hamza. The wild rose has five
 * petals. At the first start the rose opens, then each petal flies to its place above the letters.
 */
public class WordView extends View {
    /** The same letters without their marks. */
    private static final String LETTERS = "سڡا";
    /** Where each petal lands: middle x, middle y, angle, length. In thousandths of the text size, y going up. */
    private static final float[][] MARKS = {
            {890, 832, -4, 192}, {990, 652, 26, 192}, {778, 636, -30, 192}, {-100, 140, -58, 215}, {468, 640, -10, 218}};
    private static final float LEFT = -250;
    private static final float RIGHT = 1140;
    private static final float TOP = 950;
    private static final float BOTTOM = -50;
    /** The petal is drawn once in this size, then scaled. */
    private static final float PETAL = 200;
    private static final float WIDTH = 1.14f;

    private static boolean played;

    private final Path petal = Petals.petal(PETAL, WIDTH);
    private final Path veins = Petals.veins(PETAL, WIDTH);
    private final Path letters = new Path();
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint vein = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pollen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator animator;
    /** 0: an open rose. 1: the word. */
    private float written = 1;

    public WordView(Context context, AttributeSet attrs) {
        super(context, attrs);
        ink.setTypeface(ResourcesCompat.getFont(context, R.font.ruqaa_bold));
        ink.setTextSize(1000);
        ink.getTextPath(LETTERS, 0, LETTERS.length(), 0, 0, letters);
        ink.setColor(context.getColor(R.color.ink));
        fill.setColor(context.getColor(R.color.rose));
        vein.setStyle(Paint.Style.STROKE);
        vein.setStrokeCap(Paint.Cap.ROUND);
        vein.setStrokeWidth(3);
        vein.setColor(context.getColor(R.color.vein));
        pollen.setColor(context.getColor(R.color.pollen));
        // The title just below already says the name.
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(width, Math.round(width * (TOP - BOTTOM) / (RIGHT - LEFT)));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (played || !ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        played = true;
        written = 0;
        animator = ValueAnimator.ofFloat(0, 1).setDuration(1500);
        animator.setStartDelay(700);
        animator.setInterpolator(new PathInterpolator(0.45f, 0, 0.15f, 1));
        animator.addUpdateListener(a -> {
            written = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
            written = 1;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float scale = getWidth() / (RIGHT - LEFT);
        canvas.scale(scale, scale);
        canvas.translate(-LEFT, TOP);
        ink.setAlpha(Math.round(255 * between((written - 0.4f) / 0.5f)));
        canvas.drawPath(letters, ink);

        float middleX = (LEFT + RIGHT) / 2;
        float middleY = -(TOP + BOTTOM) / 2;
        // An open rose is translucent, a dot above a letter must be easy to see.
        fill.setAlpha(Math.round(mix(110, 225, written)));
        for (int i = 0; i < MARKS.length; i++) {
            float[] mark = MARKS[i];
            // One petal after the other.
            float moved = between(written * 1.4f - i * 0.1f);
            canvas.save();
            canvas.translate(mix(middleX, mark[0], moved), mix(middleY, -mark[1], moved));
            canvas.rotate(mix(i * 72 - (i > 1 ? 360 : 0), mark[2], moved));
            float size = mix(480, mark[3], moved) / PETAL;
            canvas.scale(size, size);
            // The rose turns around the base of its petals, a mark is placed by its middle.
            canvas.translate(0, PETAL / 2 * moved);
            canvas.drawPath(petal, fill);
            canvas.drawPath(veins, vein);
            canvas.restore();
        }
        if (written < 0.3f) {
            pollen.setAlpha(Math.round(255 * (1 - written / 0.3f)));
            Petals.stamens(canvas, middleX, middleY, 120, pollen);
        }
    }

    private static float mix(float from, float to, float part) {
        return from + (to - from) * part;
    }

    private static float between(float value) {
        return Math.max(0, Math.min(1, value));
    }
}
