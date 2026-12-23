package tn.chifaa.app.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import androidx.core.content.res.ResourcesCompat;
import java.util.ArrayList;
import java.util.List;
import tn.chifaa.app.R;
import tn.chifaa.app.data.Models;
import tn.chifaa.app.Dates;

/** One stem per check-in: the taller the stem, the more side effects that day. The latest check-ins only. */
public class StemChartView extends View {
    private static final int MOST = 7;
    /** The scale never goes below 5, so that a single effect does not look like a peak. */
    private static final int SMALLEST_SCALE = 5;

    private final Paint stem = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bud = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint count = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint day = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final List<Models.Checkin> shown = new ArrayList<>();

    public StemChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        stem.setColor(context.getColor(R.color.leaf));
        stem.setStyle(Paint.Style.STROKE);
        stem.setStrokeWidth(dp(2));
        stem.setStrokeCap(Paint.Cap.ROUND);
        bud.setColor(context.getColor(R.color.petal_deep));
        ground.setColor(context.getColor(R.color.line));
        ground.setStrokeWidth(dp(1));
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
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (shown.isEmpty()) {
            return;
        }
        int scale = SMALLEST_SCALE;
        for (Models.Checkin checkin : shown) {
            scale = Math.max(scale, checkin.sideEffects.size());
        }
        float budHeight = dp(22);
        float base = getHeight() - day.getTextSize() - dp(12);
        float space = base - budHeight - count.getTextSize() - dp(10);
        float step = getWidth() / (float) shown.size();
        boolean rightToLeft = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        canvas.drawLine(0, base, getWidth(), base, ground);
        for (int i = 0; i < shown.size(); i++) {
            Models.Checkin checkin = shown.get(i);
            int effects = checkin.sideEffects.size();
            // Time flows in the direction of reading.
            float x = step * ((rightToLeft ? shown.size() - 1 - i : i) + 0.5f);
            float top = base - space * effects / scale;
            if (effects > 0) {
                shape.reset();
                shape.moveTo(x, base);
                shape.quadTo(x + dp(i % 2 == 0 ? 5 : -5), (base + top) / 2, x, top);
                canvas.drawPath(shape, stem);
            }
            drawBud(canvas, x, top, budHeight, effects > 0);
            canvas.drawText(String.valueOf(effects), x, top - budHeight - dp(4), count);
            canvas.drawText(Dates.dayMonth(getContext(), checkin.checkinDate), x, getHeight() - dp(3), day);
        }
    }

    /** A closed bud, or an open outline when there was no effect that day. */
    private void drawBud(Canvas canvas, float x, float bottom, float height, boolean filled) {
        float half = height * 0.42f;
        shape.reset();
        shape.moveTo(x, bottom);
        shape.cubicTo(x - half * 1.6f, bottom - height * 0.35f, x - half, bottom - height * 0.95f, x, bottom - height);
        shape.cubicTo(x + half, bottom - height * 0.95f, x + half * 1.6f, bottom - height * 0.35f, x, bottom);
        bud.setStyle(filled ? Paint.Style.FILL : Paint.Style.STROKE);
        bud.setStrokeWidth(dp(1.5f));
        canvas.drawPath(shape, bud);
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }
}
