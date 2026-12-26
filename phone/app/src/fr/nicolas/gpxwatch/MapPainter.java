package fr.nicolas.gpxwatch;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Draws the map of the watch on the phone, with the phone's finer lines and text. No internet needed. */
final class MapPainter {
    // the kinds of tools/pack.py
    private static final int WATER = 7, CONTOUR = 8, INDEX = 9, STREAM = 10, RIVER = 11, RAIL = 12, FOOT = 13, PATH = 14, TRACK = 15, SERVICE = 16, KINDS = 22;
    private static final int LABEL = 100;
    private static final int[] DAY = {0xFFE7E0DB, 0xFFE2DDE1, 0xFFDFEBC6, 0xFFD3E2B4, 0xFFBBD9A5, 0xFFF3E7B9, 0xFFCFE3C8, 0xFF93C8EE,
        0xFFD2B48C, 0xFFBE9A6B, 0xFF7DB7E2, 0xFF7DB7E2, 0xFF8C8880, 0xFFC4553C, 0xFFC4553C, 0xFF94683A, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFF3A8, 0xFFFFDC72, 0xFFFFB75C, 0xFFF0806A};
    private static final int[] NIGHT = {0xFF292C2B, 0xFF2B2B30, 0xFF1E3022, 0xFF233321, 0xFF1D3D28, 0xFF37331F, 0xFF1F3630, 0xFF1C4C75,
        0xFF4A412E, 0xFF655639, 0xFF2A6596, 0xFF2A6596, 0xFF7A7D7A, 0xFFE58B66, 0xFFE58B66, 0xFFC09A68, 0xFF56605A, 0xFF66716A, 0xFF8F8855, 0xFFAA9048, 0xFFB97F3D, 0xFFB95F4D};
    static final int LAND_DAY = 0xFFF6F3E9, LAND_NIGHT = 0xFF171D19;
    // widths in dp when 1, 2, 4, 8, 16, 32, 64, 128 map units are 1 dp wide; 0 is hidden
    private static final float[][] WIDTHS = {
        {.8f, .8f, .7f, .5f, 0, 0, 0, 0}, {1.4f, 1.3f, 1.1f, .8f, .5f, 0, 0, 0}, {2.2f, 1.8f, 1.4f, 1, .6f, 0, 0, 0}, {4.5f, 3.6f, 2.8f, 2.2f, 1.7f, 1.3f, .9f, .6f},
        {1.8f, 1.6f, 1.4f, 1.2f, 1, .7f, .5f, 0}, {1.8f, 1.5f, 1.1f, .6f, 0, 0, 0, 0}, {2, 1.8f, 1.4f, .9f, .5f, 0, 0, 0}, {2.6f, 2.2f, 1.7f, 1.1f, .6f, 0, 0, 0},
        {5, 3.4f, 2.1f, 1.1f, 0, 0, 0, 0}, {8.5f, 6, 3.8f, 2.2f, 1.1f, 0, 0, 0}, {11, 8, 5.4f, 3.6f, 2.3f, 1.3f, .6f, 0}, {12, 9, 6.4f, 4.4f, 3, 2, 1, .5f},
        {13, 10, 7.2f, 5.2f, 3.6f, 2.4f, 1.4f, .8f}, {14, 11, 8, 6, 4.2f, 2.9f, 1.8f, 1.2f}};
    private static final float[] SIZES = {15, 13, 11.5f, 11, 11.5f, 11.5f, 10, 9.5f};      // of the labels, in dp
    private static final int[] LABELS_DAY = {0xFF22271F, 0xFF33392F, 0xFF4A5146, 0xFF6A4517, 0xFF1C639C, 0xFF35702B, 0xFF5A4310, 0xFF8A6636};
    private static final int[] LABELS_NIGHT = {0xFFF2F5F1, 0xFFD9DED8, 0xFFB5BDB4, 0xFFE0B77D, 0xFF82C2F5, 0xFF8FCB85, 0xFFE6C98F, 0xFFB09468};

    private MapPainter() { }

    /** Draws the map around a place (map units); scale is in map units per pixel, dp in pixels. Returns false where there is no map. */
    static boolean draw(Canvas canvas, Cells source, int width, int height, double x, double y, double scale, float dp, boolean night) throws IOException {
        canvas.drawColor(night ? LAND_NIGHT : LAND_DAY);
        double perDp = scale * dp, left = x - width * scale / 2, top = y - height * scale / 2;
        int level = perDp < 10 ? 0 : perDp < 40 ? 1 : 2;
        List<Cells.Cell> cells = source.in(level, left, top, left + width * scale, top + height * scale);
        int[] colors = night ? NIGHT : DAY;
        Path[] paths = new Path[KINDS];
        boolean any = false;
        for (Cells.Cell c : cells) {
            any |= c.kinds != null;
            for (int i = 0; c.kinds != null && i < c.kinds.length; i++) {
                int kind = c.kinds[i];
                if (kind >= KINDS || kind > WATER && width(kind, perDp) == 0) {
                    continue;
                }
                if (paths[kind] == null) {
                    paths[kind] = new Path();
                }
                add(paths[kind], c.points[i], kind <= WATER, (float) ((c.x - left) / scale), (float) ((c.y - top) / scale), (float) (c.size / 510 / scale));
            }
        }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStrokeJoin(Paint.Join.ROUND);
        for (int k = 0; k <= WATER; k++) {
            if (paths[k] != null) {
                p.setColor(colors[k]);
                canvas.drawPath(paths[k], p);
            }
        }
        p.setStyle(Paint.Style.STROKE);
        for (int k = WATER + 1; k <= RAIL; k++) {
            line(canvas, paths[k], p, colors[k], width(k, perDp) * dp, null);
        }
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int k = SERVICE; k < KINDS; k++) {
            float w = width(k, perDp);
            if (w >= 1.5f) {
                line(canvas, paths[k], p, night ? 0xFF0B0F0C : 0xFFA49D90, (w + 1.4f) * dp, null);
            }
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        for (int k = FOOT; k <= TRACK; k++) {
            float w = width(k, perDp) * dp;
            line(canvas, paths[k], p, colors[k], w, perDp < 6 ? new DashPathEffect(k == TRACK ? new float[] {6 * w, 1.4f * w} : new float[] {3 * w, 1.6f * w}, 0) : null);
        }
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int k = SERVICE; k < KINDS; k++) {
            // a thin white line without an edge would vanish on the light ground
            line(canvas, paths[k], p, !night && k <= SERVICE + 1 && width(k, perDp) < 1.5f ? 0xFFB5AEA2 : colors[k], width(k, perDp) * dp, null);
        }
        labels(canvas, cells, width, height, left, top, scale, perDp, dp, night);
        return any;
    }

    private static void line(Canvas canvas, Path path, Paint p, int color, float width, DashPathEffect dashes) {
        if (path != null && width > 0) {
            p.setColor(color);
            p.setStrokeWidth(width);
            p.setPathEffect(dashes);
            canvas.drawPath(path, p);
            p.setPathEffect(null);
        }
    }

    /** Areas all go round the same way, so that neighbours in one path never cancel each other out. */
    private static void add(Path path, short[] v, boolean area, float x, float y, float s) {
        int n = v.length / 2;
        boolean back = false;
        if (area) {
            long sum = 0;
            for (int i = 0, j = n - 1; i < n; j = i++) {
                sum += (long) v[2 * j] * v[2 * i + 1] - (long) v[2 * i] * v[2 * j + 1];
            }
            back = sum < 0;
        }
        for (int i = 0; i < n; i++) {
            int k = 2 * (back ? n - 1 - i : i);
            if (i == 0) {
                path.moveTo(x + v[k] * s, y + v[k + 1] * s);
            } else {
                path.lineTo(x + v[k] * s, y + v[k + 1] * s);
            }
        }
        if (area) {
            path.close();
        }
    }

    private static float width(int kind, double perDp) {
        float[] w = WIDTHS[kind - CONTOUR];
        double at = Math.max(0, Math.log(perDp) / Math.log(2));
        int i = (int) at;
        if (i >= w.length - 1) {
            return w[w.length - 1];
        }
        return w[i + 1] == 0 ? at - i < .5 ? w[i] : 0 : (float) (w[i] + (w[i + 1] - w[i]) * (at - i));
    }

    private static void labels(Canvas canvas, List<Cells.Cell> cells, int width, int height, double left, double top, double scale, double perDp, float dp, boolean night) {
        List<Cells.Label> all = new ArrayList<Cells.Label>();
        for (Cells.Cell c : cells) {
            for (Cells.Label l : c.labels) {
                int k = l.kind - LABEL;
                boolean small = k == 1 && perDp > 90 || k == 2 && perDp > 9 || k == 7 && perDp > 5 || k == 6 && perDp > 90 || (k == 4 || k == 5) && perDp > 26;
                if (k >= 0 && k < SIZES.length && !small) {
                    all.add(l);
                }
            }
        }
        Collections.sort(all, new Comparator<Cells.Label>() {
            @Override public int compare(Cells.Label a, Cells.Label b) {
                return Integer.compare(a.kind, b.kind);
            }
        });
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextAlign(Paint.Align.CENTER);
        p.setStrokeJoin(Paint.Join.ROUND);
        List<RectF> taken = new ArrayList<RectF>();
        taken.add(new RectF(width - 160 * dp, height - 20 * dp, width, height));    // MapView writes there who made the map
        Set<String> places = new HashSet<String>();
        for (Cells.Label l : all) {
            int k = l.kind - LABEL;
            float x = (float) ((l.x - left) / scale), y = (float) ((l.y - top) / scale), size = SIZES[k] * dp;
            if (x < 0 || y < 0 || x > width || y > height || k < 3 && places.contains(l.text)) {
                continue;
            }
            p.setTextSize(size);
            p.setTypeface(k < 2 ? Typeface.DEFAULT_BOLD : k == 4 || k == 5 ? Typeface.create(Typeface.DEFAULT, Typeface.ITALIC) : Typeface.DEFAULT);
            float half = p.measureText(l.text) / 2 + 5 * dp, tall = size / 2 + 4 * dp;
            RectF box = new RectF(x - half, y - tall, x + half, y + tall);
            boolean free = box.left >= 0 && box.right <= width && box.top >= 0 && box.bottom <= height;     // never half a name
            for (RectF t : taken) {
                free &= !RectF.intersects(t, box);
            }
            if (!free) {
                continue;
            }
            taken.add(box);
            if (k < 3) {
                places.add(l.text);
            }
            float base = y + size * .36f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3 * dp);
            p.setColor(night ? 0xD8101512 : 0xE0FFFFFF);
            canvas.drawText(l.text, x, base, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor((night ? LABELS_NIGHT : LABELS_DAY)[k]);
            canvas.drawText(l.text, x, base, p);
        }
    }
}
