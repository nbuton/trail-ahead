package fr.nicolas.gpxwatch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

/** The heights along a route, coloured by gradient as on the watch. A finger can follow them when somebody listens. */
final class ProfileView extends View {
    interface Listener {
        void at(double metres);
    }

    private final Track track;
    private final float dp;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint();
    private Listener listener;
    private double cursor = -1;

    ProfileView(Context c, Track track) {
        super(c);
        this.track = track;
        dp = getResources().getDisplayMetrics().density;
    }

    void listen(Listener l) {
        listener = l;
    }

    private float left() {
        paint.setTextSize(11 * dp);
        return paint.measureText(Math.round(track.high) + " m") + 9 * dp;
    }

    private float right() {
        return getWidth() - 6 * dp;
    }

    @Override protected void onDraw(Canvas canvas) {
        float left = left(), right = right(), top = 8 * dp, base = getHeight() - 18 * dp;
        double range = Math.max(30, track.high - track.low);        // a flat route must not look like mountains
        float unit = (float) ((base - top - 6 * dp) / range);
        int columns = Math.max(1, (int) ((right - left) / (1.5f * dp)));
        Path line = new Path();
        for (int k = 0; k <= columns; k++) {
            double metres = track.length * k / columns;
            float px = left + (right - left) * k / columns, py = base - 6 * dp - (float) (track.heightAt(metres) - track.low) * unit;
            if (k == 0) { line.moveTo(px, py); } else { line.lineTo(px, py); }
            if (k < columns) {
                fill.setColor(Track.color(track.gradeAt(metres)) & 0xFFFFFF | 0xB0000000);
                canvas.drawRect(Math.round(px), py, Math.round(left + (right - left) * (k + 1) / columns), base, fill);
            }
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(1.8f * dp);
        paint.setColor(getContext().getColor(R.color.ink));
        canvas.drawPath(line, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(11 * dp);
        paint.setColor(getContext().getColor(R.color.quiet));
        paint.setTextAlign(Paint.Align.RIGHT);
        float high = base - 6 * dp - (float) (track.high - track.low) * unit;
        canvas.drawText(Math.round(track.low) + " m", left - 5 * dp, base - 1 * dp, paint);
        if (base - high > 20 * dp) {
            canvas.drawText(Math.round(track.high) + " m", left - 5 * dp, Math.max(high + 4 * dp, 10 * dp), paint);
        }
        int step = Ui.step(track.length / 1000 * 52 * dp / (right - left));
        for (int km = 0; km * 1000 <= track.length; km += step) {
            float px = left + (float) (km * 1000 / track.length) * (right - left);
            paint.setTextAlign(km == 0 ? Paint.Align.LEFT : px > right - 16 * dp ? Paint.Align.RIGHT : Paint.Align.CENTER);
            canvas.drawText(km == 0 ? "0" : km + " km", px, getHeight() - 5 * dp, paint);
        }
        if (cursor >= 0) {
            float px = left + (float) (cursor / track.length) * (right - left), py = base - 6 * dp - (float) (track.heightAt(cursor) - track.low) * unit;
            paint.setColor(0xFF1E88E5);
            canvas.drawRect(px - dp, top - 6 * dp, px + dp, base, paint);
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(px, py, 6 * dp, paint);
            paint.setColor(0xFF1E88E5);
            canvas.drawCircle(px, py, 4 * dp, paint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (listener == null) {
            return super.onTouchEvent(e);
        }
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN || e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            getParent().requestDisallowInterceptTouchEvent(true);
            cursor = track.length * Math.max(0, Math.min(1, (e.getX() - left()) / (right() - left())));
            listener.at(cursor);
            invalidate();
        }
        return true;
    }
}
