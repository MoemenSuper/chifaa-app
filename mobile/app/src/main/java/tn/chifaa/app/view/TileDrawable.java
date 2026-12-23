package tn.chifaa.app.view;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.util.TypedValue;
import android.widget.ImageView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.List;
import java.util.Map;
import tn.chifaa.app.R;

/**
 * A wall of tiles, like the faience of Tunisian houses. The pattern tells the topic, the colours change from sheet to
 * sheet. Every pattern is a few rings of petals around the centre of the tile and around its four corners.
 */
public class TileDrawable extends Drawable {

    /** Sizes are fractions of the side of the tile. ink is an index in a row of INKS. */
    private record Ring(boolean corners, int count, float distance, float length, float width, float angle, int ink) {
    }

    private static final Map<String, List<Ring>> PATTERNS = Map.of(
            "Exams", List.of(centre(12, .20f, .26f, .55f, 0, 1), centre(12, .34f, .12f, .90f, 15, 2), corners(8, 0, .24f, .80f, 0, 2)),
            "Treatments", List.of(centre(4, 0, .48f, .80f, 0, 2), centre(4, 0, .40f, .60f, 45, 3), corners(4, 0, .26f, .70f, 45, 2)),
            "Side effects", List.of(centre(8, .12f, .34f, .50f, 0, 1), centre(8, .12f, .34f, .50f, 22.5f, 2), corners(12, .02f, .16f, .50f, 0, 1)),
            "Fertility", List.of(centre(3, 0, .46f, 1.10f, 0, 1), centre(3, .06f, .30f, .80f, 60, 2), corners(6, 0, .24f, .80f, 30, 1)),
            "Emotional support", List.of(centre(4, 0, .48f, 1.10f, 45, 1), corners(4, 0, .28f, 1, 45, 2)),
            "Nutrition", List.of(centre(6, .05f, .40f, .95f, 0, 2), centre(6, .14f, .20f, .70f, 0, 1), corners(6, 0, .20f, .95f, 30, 1)),
            "Physical activity", List.of(centre(6, 0, .46f, .95f, 0, 2), centre(6, .13f, .30f, .50f, 28, 3), corners(4, 0, .22f, 1, 45, 2)),
            "Rights and aid", List.of(centre(4, 0, .50f, 1.15f, 45, 2), centre(4, .08f, .30f, .70f, 45, 3), centre(4, 0, .46f, .35f, 0, 1)),
            "Daily life", List.of(centre(16, .20f, .24f, .42f, 0, 1), centre(8, 0, .22f, 1, 0, 2), corners(4, 0, .34f, 1.10f, 45, 1)),
            "Body image", List.of(centre(4, 0, .46f, 1.20f, 0, 1), centre(4, 0, .26f, .90f, 45, 2), corners(4, .06f, .24f, .80f, 45, 2)));

    /** Ground, then three inks. Alpha in percent: the inks are translucent, so crossing petals get deeper. */
    private static final int[][] INKS = {
            {R.color.blush, R.color.petal_deep, R.color.rose, R.color.surface},
            {R.color.petal, R.color.petal_deep, R.color.rose, R.color.surface},
            {R.color.wine, R.color.petal_deep, R.color.on_wine, R.color.pink},
            {R.color.peach, R.color.petal_deep, R.color.rose, R.color.surface}};
    private static final int[] STRENGTH = {100, 72, 82, 100};

    /** A tile is drawn once, then repeated: drawing hundreds of petals while a list scrolls would be slow. */
    private static final LruCache<String, Bitmap> DRAWN = new LruCache<>(48);

    private final Paint wall = new Paint();

    /** @param look any number: it chooses the colours */
    private TileDrawable(Context context, String topic, int look, float tileDp) {
        int side = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, tileDp, context.getResources().getDisplayMetrics()));
        int inks = Math.floorMod(look, INKS.length);
        int night = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        String key = topic + inks + "/" + side + "/" + night;
        Bitmap tile = DRAWN.get(key);
        if (tile == null) {
            tile = draw(context, PATTERNS.getOrDefault(String.valueOf(topic), PATTERNS.get("Daily life")), INKS[inks], side);
            DRAWN.put(key, tile);
        }
        wall.setShader(new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
    }

    public static void show(ImageView view, String topic, int look, float tileDp) {
        view.setImageDrawable(new TileDrawable(view.getContext(), topic, look, tileDp));
    }

    private static Ring centre(int count, float distance, float length, float width, float angle, int ink) {
        return new Ring(false, count, distance, length, width, angle, ink);
    }

    private static Ring corners(int count, float distance, float length, float width, float angle, int ink) {
        return new Ring(true, count, distance, length, width, angle, ink);
    }

    private static Bitmap draw(Context context, List<Ring> pattern, int[] inks, int side) {
        Bitmap tile = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(tile);
        canvas.drawColor(context.getColor(inks[0]));
        Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (Ring ring : pattern) {
            int color = context.getColor(inks[ring.ink]);
            ink.setColor(Color.argb(255 * STRENGTH[ring.ink] / 100, Color.red(color), Color.green(color), Color.blue(color)));
            Path petal = Petals.petal(ring.length * side, ring.width);
            float distance = ring.distance * side;
            if (!ring.corners) {
                Petals.ring(canvas, side / 2f, side / 2f, petal, ring.count, distance, ring.angle, ink);
                continue;
            }
            for (int corner = 0; corner < 4; corner++) {
                Petals.ring(canvas, corner % 2 * side, corner / 2 * side, petal, ring.count, distance, ring.angle, ink);
            }
        }
        ink.setColor(context.getColor(R.color.pollen));
        Petals.stamens(canvas, side / 2f, side / 2f, side * 0.06f, ink);
        return tile;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        canvas.save();
        canvas.translate(getBounds().left, getBounds().top);
        canvas.drawRect(0, 0, getBounds().width(), getBounds().height(), wall);
        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        wall.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter filter) {
        wall.setColorFilter(filter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
