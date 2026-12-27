package fr.nicolas.gpxwatch;

import android.app.Activity;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONException;

/** A simple route: a start, which is the position of the phone at first, and an end. The way between them is found on the phone. */
public class PlanActivity extends Activity {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static Router router;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Here here = new Here(this);
    private MapView map;
    private LinearLayout top, panel;
    private TextView fromText, toText, words, calm, direct;
    private View add;
    private Places.Place from, to;
    private boolean quiet = true;               // rather paths and small roads than the shortest way
    private boolean tapStart;                   // the next tap on the map is the start
    private boolean locating;
    private Route route;                        // between the two, or null
    private volatile int wanted;                       // the number of the last request

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout page = new FrameLayout(this);
        double[] first = first();
        map = new MapView(this, first[0], first[1], this::tapped);
        page.addView(map);

        top = Ui.row(this);
        top.setBackground(Ui.shape(this, R.color.card, 24));
        top.setPadding(dp(4), dp(6), dp(12), dp(6));
        top.setClickable(true);                 // a touch beside the lines must not move the map
        top.addView(Ui.round(this, R.drawable.ic_back, R.string.back, 0, v -> finish()), new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout lines = Ui.column(this);
        fromText = line(lines, 0xFF2E9E4F, R.string.from, v -> choose(true));
        toText = line(lines, 0xFFD32F2F, R.string.to, v -> choose(false));
        top.addView(lines, Ui.share());
        FrameLayout.LayoutParams high = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        high.setMargins(dp(12), dp(12), dp(12), 0);
        page.addView(top, high);

        panel = Ui.column(this);
        panel.setBackground(Ui.shape(this, R.color.card, 24));
        panel.setPadding(dp(16), dp(14), dp(16), dp(14));
        panel.setClickable(true);
        words = Ui.text(this, "", 17, R.color.ink, true);
        panel.addView(words);
        LinearLayout kinds = Ui.row(this);
        calm = kind(kinds, R.string.calm, true);
        direct = kind(kinds, R.string.direct, false);
        panel.addView(kinds, Ui.below(this, 10));
        add = Ui.button(this, R.drawable.ic_watch, R.string.send, true, v -> save());
        panel.addView(add, Ui.below(this, 12));
        FrameLayout.LayoutParams low = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        low.setMargins(dp(12), 0, dp(12), dp(12));
        page.addView(panel, low);
        page.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> pad());
        panel.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> pad());
        setContentView(page);
        mark();
        say(R.string.planhelp);
        locate();
    }

    /** What the map shows before anything is chosen: where the newest route starts. */
    private double[] first() {
        List<Library.Entry> all = Library.get(this).all();
        try {
            if (!all.isEmpty()) {
                double[][] p = all.get(0).places(250);
                return new double[] {p[0][0], p[1][0]};
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);     // checked when the route was read
        }
        return new double[] {48.8566, 2.3522};
    }

    private TextView line(LinearLayout lines, int color, int label, View.OnClickListener action) {
        LinearLayout l = Ui.row(this);
        l.setMinimumHeight(dp(48));
        l.setPadding(dp(6), 0, dp(6), 0);
        l.setBackground(Ui.touchable(this, 0, 14));
        View dot = new View(this);
        android.graphics.drawable.GradientDrawable round = new android.graphics.drawable.GradientDrawable();
        round.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        round.setColor(color);
        dot.setBackground(round);
        l.addView(dot, new LinearLayout.LayoutParams(dp(12), dp(12)));
        LinearLayout both = Ui.column(this);
        both.setPadding(dp(12), 0, 0, 0);
        both.addView(Ui.text(this, getString(label), 12, R.color.quiet, false));
        TextView t = Ui.text(this, "", 16, R.color.ink, false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        both.addView(t);
        l.addView(both, Ui.share());
        l.setOnClickListener(action);
        Ui.role(l);
        lines.addView(l);
        return t;
    }

    private TextView kind(LinearLayout row, int label, final boolean paths) {
        TextView t = Ui.text(this, getString(label), 15, R.color.ink, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        t.setPadding(dp(8), dp(6), dp(8), dp(6));
        t.setOnClickListener(v -> {
            if (quiet != paths) {
                quiet = paths;
                mark();
                find(false);
            }
        });
        Ui.role(t);
        LinearLayout.LayoutParams p = Ui.share();
        p.leftMargin = row.getChildCount() == 0 ? 0 : dp(8);
        row.addView(t, p);
        return t;
    }

    /** The route stays clear of what lies over the map. */
    private void pad() {
        float dp = getResources().getDisplayMetrics().density;
        map.pad(28, Math.round(top.getBottom() / dp) + 24, 28, Math.round((map.getHeight() - panel.getTop()) / dp) + 36);
    }

    private void choose(final boolean start) {
        PlaceSearch.show(this, start ? R.string.from : R.string.to, () -> {
            if (start) {
                from = null;
                locate();
            } else {
                here.find(2, l -> {
                    if (l == null) {
                        Toast.makeText(this, R.string.nohere, Toast.LENGTH_LONG).show();
                    } else {
                        set(false, place(getString(R.string.herename), l.getLatitude(), l.getLongitude()), true);
                    }
                });
            }
        }, () -> {
            tapStart = start;
            say(start ? R.string.tapstart : R.string.tapend);
        }, p -> set(start, p, true));
    }

    private static Places.Place place(String name, double lat, double lon) {
        Places.Place p = new Places.Place();
        p.name = name;
        p.lat = lat;
        p.lon = lon;
        return p;
    }

    /** Takes the position of the phone as the start. */
    private void locate() {
        locating = true;
        mark();
        here.find(2, (Location l) -> {
            locating = false;
            if (from != null) {
                return;                         // another start was chosen meanwhile
            }
            if (l == null) {
                Toast.makeText(this, R.string.nohere, Toast.LENGTH_LONG).show();
                mark();
            } else {
                set(true, place(getString(R.string.herename), l.getLatitude(), l.getLongitude()), true);
            }
        });
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        here.answered(request);
    }

    private void tapped(double lat, double lon) {
        boolean start = tapStart;
        tapStart = false;
        set(start, place(getString(R.string.mappoint), lat, lon), false);
    }

    private void set(boolean start, Places.Place p, boolean move) {
        if (start) {
            from = p;
        } else {
            to = p;
        }
        if (move && (from == null || to == null)) {
            map.look(p.lat, p.lon);
        }
        find(move);
    }

    /** Shows what is chosen now. */
    private void mark() {
        fromText.setText(from != null ? from.name : getString(locating ? R.string.locating : R.string.nostart));
        toText.setText(to != null ? to.name : getString(R.string.noend));
        fromText.setTextColor(getColor(from == null ? R.color.quiet : R.color.ink));
        toText.setTextColor(getColor(to == null ? R.color.quiet : R.color.ink));
        for (TextView t : new TextView[] {calm, direct}) {
            boolean on = (t == calm) == quiet;
            t.setBackground(Ui.touchable(this, on ? R.color.soft : 0, 16));
            t.setTextColor(getColor(on ? R.color.accent : R.color.quiet));
            t.setSelected(on);
        }
        map.plan(from == null ? null : new double[] {from.lat, from.lon}, to == null ? null : new double[] {to.lat, to.lon}, route == null ? null : new Track(route));
        add.setVisibility(route == null ? View.GONE : View.VISIBLE);
        ((View) calm.getParent()).setVisibility(from == null || to == null ? View.GONE : View.VISIBLE);
    }

    private void say(int message) {
        words.setText(message);
    }

    /** Looks for the way between the two places; fit shows all of it afterwards. */
    private void find(final boolean fit) {
        final int number = ++wanted;
        route = null;
        mark();
        if (from == null || to == null) {
            say(to == null ? R.string.planhelp : locating ? R.string.locating : R.string.planstart);
            return;
        }
        say(R.string.planning);
        final Places.Place a = from, b = to;
        final boolean paths = quiet;
        final MapShop shop = MapShop.get(this);
        final String named = getString(R.string.toplace, b.name), plain = getString(R.string.plainroute);
        final boolean tap = b.name.equals(getString(R.string.mappoint)) || b.name.equals(getString(R.string.herename));
        final Cells cells = MapView.cells(this);
        WORKER.execute(() -> {
            if (number != wanted) {
                return;                         // something else was chosen already
            }
            Route r = null;
            int problem = shop.installed() ? R.string.noway : R.string.nomaps;
            try {
                if (router == null) {
                    router = new Router(shop, cells);
                }
                r = Route.planned(tap ? plain : named, router.find(a.lat, a.lon, b.lat, b.lon, paths), shop);
            } catch (Router.NoWay e) {
                problem = e.far ? R.string.toofar : problem;
            } catch (IOException e) {
                Log.w("gpxwatch", e);
            } catch (OutOfMemoryError e) {      // the whole of a large city
                Log.w("gpxwatch", e);
                router.forget();
                problem = R.string.toofar;
            }
            final Route done = r;
            final int message = problem;
            handler.post(() -> {
                if (number != wanted || isDestroyed()) {
                    return;
                }
                route = done;
                mark();
                if (done == null) {
                    say(message);
                    return;
                }
                words.setText(getString(R.string.summary, MapActivity.km(done.length), done.up));
                if (fit) {
                    pad();
                    map.fit();
                }
            });
        });
    }

    private void save() {
        final Route r = route;
        if (r == null) {
            return;
        }
        route = null;                           // a second tap must not add it twice
        try {
            Library.get(this).add(r);
        } catch (IOException e) {
            Log.w("gpxwatch", e);
            route = r;
            Toast.makeText(this, R.string.notsaved, Toast.LENGTH_LONG).show();
            return;
        }
        WatchService.start(this);
        Toast.makeText(this, R.string.added, Toast.LENGTH_LONG).show();
        finish();                               // back to the list, where the route is open now
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
