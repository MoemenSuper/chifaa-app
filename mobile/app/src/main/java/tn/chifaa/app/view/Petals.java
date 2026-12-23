package tn.chifaa.app.view;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Every picture in the app is made of one shape: the petal of the wild rose. This class draws it. */
final class Petals {
    private static final int STAMENS = 14;

    private Petals() {
    }

    /**
     * One petal, with its base at (0, 0) and its tip pointing up. The two halves are not quite the same, as in nature.
     *
     * @param width 1 for a normal petal, less for a slim one
     */
    static Path petal(float length, float width) {
        float l = length;
        float w = length * 0.62f * width;
        Path path = new Path();
        path.moveTo(0, 0);
        path.cubicTo(-w * 0.55f, -l * 0.12f, -w * 1.12f, -l * 0.62f, -w * 0.62f, -l * 0.90f);
        path.cubicTo(-w * 0.36f, -l * 1.04f, -w * 0.12f, -l * 1.01f, 0, -l * 0.94f);
        path.cubicTo(w * 0.12f, -l * 1.01f, w * 0.42f, -l * 1.05f, w * 0.66f, -l * 0.88f);
        path.cubicTo(w * 1.10f, -l * 0.58f, w * 0.50f, -l * 0.10f, 0, 0);
        path.close();
        return path;
    }

    /** The fine lines from the base to the edge of a petal. */
    static Path veins(float length, float width) {
        Path path = new Path();
        for (int i = -2; i <= 2; i++) {
            float side = i * length * width;
            path.moveTo(0, -length * 0.12f);
            path.cubicTo(side * 0.07f, -length * 0.35f, side * 0.15f, -length * 0.55f,
                    side * 0.17f, -length * (0.78f - Math.abs(i) * 0.06f));
        }
        return path;
    }

    /** The same petal several times around a point. */
    static void ring(Canvas canvas, float x, float y, Path petal, int count, float distance, float firstAngle, Paint ink) {
        for (int i = 0; i < count; i++) {
            canvas.save();
            canvas.translate(x, y);
            canvas.rotate(firstAngle + i * 360f / count);
            canvas.translate(0, -distance);
            canvas.drawPath(petal, ink);
            canvas.restore();
        }
    }

    /** The yellow heart of the flower. */
    static void stamens(Canvas canvas, float x, float y, float radius, Paint pollen) {
        pollen.setStrokeWidth(Math.max(radius * 0.06f, 1));
        for (int i = 0; i < STAMENS; i++) {
            double angle = 2 * Math.PI * i / STAMENS;
            float length = radius * (i % 2 == 0 ? 1 : 0.72f);
            float endX = x + (float) Math.sin(angle) * length;
            float endY = y - (float) Math.cos(angle) * length;
            canvas.drawLine(x, y, endX, endY, pollen);
            canvas.drawCircle(endX, endY, radius * 0.10f, pollen);
        }
        canvas.drawCircle(x, y, radius * 0.32f, pollen);
    }
}
