package fr.nicolas.gpxwatch;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.OverScroller;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A route on the offline map. Still in the list; with moving and zooming on its own screen, and where a route is planned. */
final class MapView extends View {
    private static final double CLOSEST = .25, FARTHEST = 1500;     // map units per dp
    private static final float MORE = 1.3f;     // the drawn map is larger than the screen, so that moving shows no empty edge at once
    private static final int WAIT_MS = 60;      // after a movement, before the map is drawn again
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final LruCache<String, Picture> STILL = new LruCache<String, Picture>(6);    // for the list
    private static Cells cells;

    /** A drawn piece of the map. */
    private static final class Picture {
        Bitmap image;
        double x, y, scale;
        boolean known;                          // there is a map here
    }

    /** Hears of a tap on the map. */
    interface Tap {
        void at(double lat, double lon);
    }

    private Track track;                        // null while a route is planned and there is none yet
    private Tap tap;
    private double[] start, end;                // chosen places without a route, in map units, or null
    private final int id;
    private final boolean moves;
    private final float dp;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path shape = new Path(), line = new Path(), arrow = new Path();   // the route from its corner in map units, and on the screen
    private final Matrix matrix = new Matrix();
    private final Runnable drawAgain = new Runnable() {
        @Override public void run() { request(); }
    };
    private ScaleGestureDetector pinch;
    private GestureDetector touch;
    private OverScroller scroller;
    private int flingX, flingY;
    private Picture picture;
    private double x, y, scale;                 // the middle of the view in map units, and map units per pixel
    private boolean night, moved;
    private volatile int wanted;                // the number of the last request
    private int padLeft, padTop, padRight, padBottom;
    private double cursor = -1;                 // metres along the route, or -1

    MapView(Context c, Library.Entry e, Track track, boolean moves) {
        super(c);
        this.track = track;
        this.moves = moves;
        id = e.id;
        dp = getResources().getDisplayMetrics().density;
        night = Ui.night(c);
        trace();
        setContentDescription(e.name);
        pad(20, 20, 20, 20);
        if (moves) {
            listen(c);
        }
    }

    /** A map to plan a route on, around a place at first. */
    MapView(Context c, double lat, double lon, Tap tap) {
        super(c);
        this.tap = tap;
        moves = true;
        id = 0;
        dp = getResources().getDisplayMetrics().density;
        night = Ui.night(c);
        setContentDescription(c.getString(R.string.planmap));
        listen(c);
        look(lat, lon);
    }

    /** Moves to a place, with the streets around it. */
    void look(double lat, double lon) {
        x = MapShop.x(lon);
        y = MapShop.y(lat);
        scale = 12 / dp;
        moved = true;
        request();
        invalidate();
    }

    /** The chosen places {latitude, longitude}, and the route between them; each can be null. */
    void plan(double[] from, double[] to, Track route) {
        start = from == null ? null : new double[] {MapShop.x(from[1]), MapShop.y(from[0])};
        end = to == null ? null : new double[] {MapShop.x(to[1]), MapShop.y(to[0])};
        track = route;
        trace();
        invalidate();
    }

    private void trace() {
        shape.rewind();
        for (int i = 0; track != null && i < track.x.length; i++) {
            float px = (float) (track.x[i] - track.left), py = (float) (track.y[i] - track.top);
            if (i == 0) { shape.moveTo(px, py); } else { shape.lineTo(px, py); }
        }
    }

    static synchronized Cells cells(Context c) {
        if (cells == null) {
            cells = new Cells(MapShop.get(c));
        }
        return cells;
    }

    /** Space in dp that the whole route leaves free, for what lies over the map. */
    void pad(int left, int top, int right, int bottom) {
        padLeft = Math.round(left * dp);
        padTop = Math.round(top * dp);
        padRight = Math.round(right * dp);
        padBottom = Math.round(bottom * dp);
        if (!moved) {
            fit();
        }
    }

    /** Shows the whole route. */
    void fit() {
        double w = getWidth() - padLeft - padRight, h = getHeight() - padTop - padBottom;
        if (w <= 0 || h <= 0 || track == null) {
            return;
        }
        moved = false;
        scale = limit(Math.max((track.right - track.left) / w, (track.bottom - track.top) / h));
        scale = Math.max(scale, .8 / dp);       // a very short route needs some surroundings
        x = (track.left + track.right) / 2 + scale * (padRight - padLeft) / 2;
        y = (track.top + track.bottom) / 2 + scale * (padBottom - padTop) / 2;
        request();
        invalidate();
    }

    void setNight(boolean on) {
        night = on;
        request();
    }

    boolean isNight() {
        return night;
    }

    /** Marks a place on the route, and brings it into view. */
    void setCursor(double metres) {
        cursor = metres;
        float px = screenX(track.xAt(metres)), py = screenY(track.yAt(metres)), edge = 24 * dp;
        if (px < padLeft || px > getWidth() - padRight || py < padTop || py > getHeight() - padBottom + edge) {
            x = track.xAt(metres) + scale * (padRight - padLeft) / 2;
            y = track.yAt(metres) + scale * (padBottom - padTop) / 2;
            moved = true;
            later();
        }
        invalidate();
    }

    private double limit(double s) {
        return Math.max(CLOSEST / dp, Math.min(FARTHEST / dp, s));
    }

    private float screenX(double mapX) {
        return (float) ((mapX - x) / scale) + getWidth() / 2f;
    }

    private float screenY(double mapY) {
        return (float) ((mapY - y) / scale) + getHeight() / 2f;
    }

    @Override protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
        if (moved) {
            request();
        } else {
            fit();
        }
    }

    private void later() {
        handler.removeCallbacks(drawAgain);
        handler.postDelayed(drawAgain, WAIT_MS);
    }

    /** Has the map drawn for the place that is shown now. */
    private void request() {
        handler.removeCallbacks(drawAgain);
        if (getWidth() == 0 || getHeight() == 0 || scale == 0) {
            return;
        }
        final int number = ++wanted;
        final String key = id + " " + getWidth() + " " + getHeight() + " " + night + " " + MapShop.get(getContext()).version();
        Picture ready = moves ? null : STILL.get(key);
        if (ready != null) {
            picture = ready;
            invalidate();
            return;
        }
        final Picture p = new Picture();
        p.x = x;
        p.y = y;
        p.scale = scale;
        final float more = moves ? MORE : 1;
        final int w = Math.round(getWidth() * more), h = Math.round(getHeight() * more);
        final boolean dark = night;
        final Context app = getContext().getApplicationContext();
        WORKER.execute(new Runnable() {
            @Override public void run() {
                if (number != wanted) {
                    return;                     // it has moved on already
                }
                try {
                    p.image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    p.known = MapPainter.draw(new Canvas(p.image), cells(app), w, h, p.x, p.y, p.scale, dp, dark);
                } catch (IOException e) {
                    Log.w("gpxwatch", e);       // the route is still shown, without a map
                    return;
                } catch (OutOfMemoryError e) {
                    Log.w("gpxwatch", e);
                    return;
                }
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (!moves && p.known) {
                            STILL.put(key, p);
                        }
                        if (number == wanted || moves && dark == night) {
                            picture = p;
                            invalidate();
                        }
                    }
                });
            }
        });
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        handler.removeCallbacks(drawAgain);
        wanted++;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (picture == null) {
            request();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawColor(night ? MapPainter.LAND_NIGHT : MapPainter.LAND_DAY);
        if (scale == 0) {
            return;
        }
        if (picture != null) {
            float k = (float) (picture.scale / scale);
            matrix.setScale(k, k);
            matrix.postTranslate(screenX(picture.x) - picture.image.getWidth() * k / 2, screenY(picture.y) - picture.image.getHeight() * k / 2);
            canvas.drawBitmap(picture.image, matrix, paint);
        }
        if (track != null) {
            drawRoute(canvas);
        }
        if (end != null) {
            dot(canvas, screenX(end[0]), screenY(end[1]), 9, 0xFFD32F2F);
        }
        if (start != null) {
            dot(canvas, screenX(start[0]), screenY(start[1]), 9, 0xFF2E9E4F);
        }
        drawNotes(canvas);
    }

    private void drawRoute(Canvas canvas) {
        matrix.setScale((float) (1 / scale), (float) (1 / scale));
        matrix.postTranslate(screenX(track.left), screenY(track.top));
        shape.transform(matrix, line);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(night ? 0xFF0B0F0C : 0xFFFFFFFF);
        paint.setStrokeWidth((moves ? 8 : 7) * dp);
        canvas.drawPath(line, paint);
        paint.setColor(getContext().getColor(night ? R.color.track_night : R.color.track_day));
        paint.setStrokeWidth((moves ? 5 : 4) * dp);
        canvas.drawPath(line, paint);
        drawArrows(canvas);
        if (moves) {
            drawKilometres(canvas);
        }
        int last = track.x.length - 1;
        dot(canvas, screenX(track.x[last]), screenY(track.y[last]), 7, 0xFFD32F2F);
        dot(canvas, screenX(track.x[0]), screenY(track.y[0]), 7, 0xFF2E9E4F);
        if (cursor >= 0) {
            dot(canvas, screenX(track.xAt(cursor)), screenY(track.yAt(cursor)), 9, 0xFF1E88E5);
        }
    }

    private void dot(Canvas canvas, float px, float py, float size, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(px, py, size * dp, paint);
        paint.setColor(color);
        canvas.drawCircle(px, py, (size - 2.5f) * dp, paint);
    }

    /** The direction to run in. */
    private void drawArrows(Canvas canvas) {
        PathMeasure m = new PathMeasure(line, false);
        float[] at = new float[2], to = new float[2];
        float step = Math.max(64 * dp, m.getLength() / 400), s = (moves ? 2.4f : 1.8f) * dp;
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xFFFFFFFF);
        paint.setStrokeWidth(1.4f * dp);
        for (float d = step / 2; d < m.getLength(); d += step) {
            if (!m.getPosTan(d, at, to) || at[0] < 0 || at[1] < 0 || at[0] > getWidth() || at[1] > getHeight()) {
                continue;
            }
            arrow.rewind();
            arrow.moveTo(at[0] - s * (to[0] - to[1]), at[1] - s * (to[1] + to[0]));
            arrow.lineTo(at[0] + s * .4f * to[0], at[1] + s * .4f * to[1]);
            arrow.lineTo(at[0] - s * (to[0] + to[1]), at[1] - s * (to[1] - to[0]));
            canvas.drawPath(arrow, paint);
        }
    }

    private void drawKilometres(Canvas canvas) {
        double pixel = track.length / Math.max(1, new PathMeasure(line, false).getLength());      // metres
        int step = Ui.step(pixel * 90 * dp / 1000);
        paint.setTextSize(11 * dp);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        for (int km = step; km * 1000 < track.length; km += step) {
            float px = screenX(track.xAt(km * 1000)), py = screenY(track.yAt(km * 1000));
            if (px < -20 * dp || py < -20 * dp || px > getWidth() + 20 * dp || py > getHeight() + 20 * dp) {
                continue;
            }
            float half = Math.max(8.5f * dp, paint.measureText("" + km) / 2 + 5 * dp);
            RectF box = new RectF(px - half, py - 8.5f * dp, px + half, py + 8.5f * dp);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            canvas.drawRoundRect(box, 9 * dp, 9 * dp, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * dp);
            paint.setColor(getContext().getColor(R.color.track_day));
            canvas.drawRoundRect(box, 9 * dp, 9 * dp, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF22271F);
            canvas.drawText("" + km, px, py + 4 * dp, paint);
        }
        paint.setTypeface(Typeface.DEFAULT);
    }

    /** Who made the map, or that there is none; and a scale. */
    private void drawNotes(Canvas canvas) {
        float bottom = getHeight() - (moves ? padBottom - 36 * dp : 0) - 6 * dp;
        paint.setTextSize(10 * dp);
        paint.setTextAlign(Paint.Align.RIGHT);
        note(canvas, "© OpenStreetMap, Overture", getWidth() - 8 * dp, bottom);
        if (picture != null && !picture.known) {
            paint.setTextSize(13 * dp);
            paint.setTextAlign(Paint.Align.CENTER);
            note(canvas, getContext().getString(R.string.nomaphere), getWidth() / 2f, padTop + (moves ? 8 : 0) * dp);
        }
        if (!moves) {
            return;
        }
        double metre = 40075016.7 / (1 << 25) * Math.cos(Math.toRadians(MapShop.lat(y))) * scale;    // metres per pixel
        double most = metre * 100 * dp, round = Math.pow(10, Math.floor(Math.log10(most)));
        round *= most / round >= 5 ? 5 : most / round >= 2 ? 2 : 1;
        float wide = (float) (round / metre), from = 12 * dp;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(night ? 0xFFF2F5F1 : 0xFF22271F);
        canvas.drawRect(from, bottom - 1 * dp, from + wide, bottom + 1 * dp, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(11 * dp);
        note(canvas, round >= 1000 ? Math.round(round / 1000) + " km" : Math.round(round) + " m", from, bottom - 5 * dp);
    }

    private void note(Canvas canvas, String s, float px, float py) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3 * dp);
        paint.setColor(night ? 0xD8101512 : 0xE0FFFFFF);
        canvas.drawText(s, px, py, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(night ? 0xFFD9DED8 : 0xFF4A5146);
        canvas.drawText(s, px, py, paint);
    }

    // moving and zooming

    private void listen(Context c) {
        scroller = new OverScroller(c);
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                zoom(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                return true;
            }
        });
        touch = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) {
                scroller.forceFinished(true);
                return true;
            }

            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                move(dx, dy);
                return true;
            }

            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                flingX = flingY = 0;
                scroller.fling(0, 0, (int) -vx, (int) -vy, -100000, 100000, -100000, 100000);
                postInvalidateOnAnimation();
                return true;
            }

            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (tap != null) {
                    tap.at(MapShop.lat(y + (e.getY() - getHeight() / 2f) * scale), MapShop.lon(x + (e.getX() - getWidth() / 2f) * scale));
                }
                return true;
            }

            @Override public boolean onDoubleTap(MotionEvent e) {
                zoom(2, e.getX(), e.getY());
                return true;
            }
        });
    }

    private void move(float dx, float dy) {
        x += dx * scale;
        y += dy * scale;
        moved = true;
        later();
        invalidate();
    }

    /** Zooms while the place under the finger stays where it is. */
    private void zoom(float factor, float px, float py) {
        double before = scale;
        scale = limit(scale / factor);
        x += (px - getWidth() / 2f) * (before - scale);
        y += (py - getHeight() / 2f) * (before - scale);
        moved = true;
        later();
        invalidate();
    }

    @Override public void computeScroll() {
        if (scroller != null && scroller.computeScrollOffset()) {
            move(scroller.getCurrX() - flingX, scroller.getCurrY() - flingY);
            flingX = scroller.getCurrX();
            flingY = scroller.getCurrY();
            postInvalidateOnAnimation();
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!moves) {
            return super.onTouchEvent(e);
        }
        pinch.onTouchEvent(e);
        touch.onTouchEvent(e);
        return true;
    }
}
