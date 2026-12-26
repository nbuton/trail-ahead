package fr.nicolas.gpxwatch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** The shape of a route above its height profile, coloured by gradient as on the watch. */
final class RouteView extends View {
    private static final int[] COLORS = {0xFF4CAF50, 0xFFE8C020, 0xFFFF8C1A, 0xFFE53935, 0xFF8E24AA};
    private final Library.Entry route;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint();
    private final float dp;

    RouteView(Context c, Library.Entry route) {
        super(c);
        this.route = route;
        dp = getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(3 * dp);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setColor(c.getColor(R.color.track));
    }

    private int value(int i, int at) {
        byte[] b = route.points;
        return (b[i * Route.POINT + at] & 255) | (b[i * Route.POINT + at + 1] & 255) << 8;
    }

    @Override protected void onDraw(Canvas canvas) {
        int n = route.points.length / Route.POINT, right = 1, bottom = 1, low = 32767, high = -32768;
        for (int i = 0; i < n; i++) {
            right = Math.max(right, value(i, 0));
            bottom = Math.max(bottom, value(i, 2));
            low = Math.min(low, (short) value(i, 6));
            high = Math.max(high, (short) value(i, 6));
        }
        float pad = 6 * dp, profile = 44 * dp, w = getWidth() - 2 * pad, h = getHeight() - profile - 3 * pad;
        float scale = Math.min(w / right, h / bottom), x0 = pad + (w - right * scale) / 2, y0 = pad + (h - bottom * scale) / 2;
        Path p = new Path();
        for (int i = 0; i < n; i++) {
            float x = x0 + value(i, 0) * scale, y = y0 + value(i, 2) * scale;
            if (i == 0) { p.moveTo(x, y); } else { p.lineTo(x, y); }
        }
        canvas.drawPath(p, line);
        float base = getHeight() - pad, end = Math.max(1, value(n - 1, 4)), range = Math.max(30, high - low);
        double unit = route.length / (double) end;
        int columns = (int) (w / (2 * dp)), i = 0;
        for (int k = 0; k < columns; k++) {
            float at = end * k / columns;
            while (i < n - 2 && value(i + 1, 4) < at) { i++; }
            // average gradient over about 200 m
            int a = i, b = Math.min(n - 1, i + 1);
            while (b < n - 1 && (value(b, 4) - value(a, 4)) * unit < 200) { b++; }
            double metres = Math.max(1, (value(b, 4) - value(a, 4)) * unit), grade = 100 * ((short) value(b, 6) - (short) value(a, 6)) / metres;
            fill.setColor(COLORS[grade < 3 ? 0 : grade < 6 ? 1 : grade < 10 ? 2 : grade < 15 ? 3 : 4]);
            float top = base - 4 * dp - (profile - 4 * dp) * ((short) value(i, 6) - low) / range;
            canvas.drawRect(pad + k * 2 * dp, top, pad + (k + 1) * 2 * dp, base, fill);
        }
    }
}
