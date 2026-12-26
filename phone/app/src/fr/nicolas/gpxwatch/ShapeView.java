package fr.nicolas.gpxwatch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** The outline of a route as a small picture, for the list. */
final class ShapeView extends View {
    private final Track track;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    ShapeView(Context c, Track track) {
        super(c);
        this.track = track;
        setBackground(Ui.shape(c, R.color.soft, 12));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Ui.dp(c, 2));
        paint.setColor(c.getColor(R.color.track));
    }

    @Override protected void onDraw(Canvas canvas) {
        double w = track.right - track.left, h = track.bottom - track.top, k = (getWidth() - 2 * Ui.dp(getContext(), 10)) / Math.max(1, Math.max(w, h));
        Path p = new Path();
        for (int i = 0; i < track.x.length; i++) {
            float x = (float) (getWidth() / 2f + (track.x[i] - track.left - w / 2) * k), y = (float) (getHeight() / 2f + (track.y[i] - track.top - h / 2) * k);
            if (i == 0) { p.moveTo(x, y); } else { p.lineTo(x, y); }
        }
        canvas.drawPath(p, paint);
    }
}
