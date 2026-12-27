package fr.nicolas.gpxwatch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The maps on this phone: download France and other countries, and delete them again. Zones for the watch are cut from these. */
public class PhoneMapsActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            show();
            handler.postDelayed(this, 1000);
        }
    };
    private LinearLayout list;
    private TextView space;
    private List<Countries.Country> all = new ArrayList<Countries.Country>();
    private boolean offline;            // the list of the countries could not be read
    private String shown = "";

    static String name(Context c, String code) {
        return code.equals(Countries.BORDERS) ? c.getString(R.string.borders)
                : new Locale("", code).getDisplayCountry(c.getResources().getConfiguration().getLocales().get(0));
    }

    /** At least 1: a small island has less. */
    private static long megabytes(long bytes) {
        return Math.max(1, bytes / 1000000);
    }

    /** Starts a download; asks first when it would use up mobile data. */
    static void download(final Activity a, final String code, long bytes) {
        ConnectivityManager net = a.getSystemService(ConnectivityManager.class);
        if (!net.isActiveNetworkMetered() || net.getActiveNetwork() == null) {      // without internet it waits for it
            DownloadService.start(a, code);
            return;
        }
        new AlertDialog.Builder(a).setTitle(name(a, code)).setMessage(a.getString(R.string.metered, megabytes(bytes)))
                .setPositiveButton(R.string.download, (d, w) -> DownloadService.start(a, code)).setNegativeButton(R.string.cancel, null).show();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = Ui.column(this);
        page.setPadding(dp(16), dp(12), dp(16), dp(28));
        LinearLayout head = Ui.row(this);
        head.addView(Ui.round(this, R.drawable.ic_back, R.string.back, 0, v -> finish()), new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = Ui.text(this, getString(R.string.phonemaps), 24, R.color.ink, true);
        title.setPadding(dp(6), 0, 0, 0);
        head.addView(title, Ui.share());
        page.addView(head);
        page.addView(Ui.text(this, getString(R.string.phonemapshelp), 14, R.color.quiet, false), Ui.below(this, 6));
        space = Ui.text(this, "", 14, R.color.quiet, false);
        page.addView(space, Ui.below(this, 6));
        list = Ui.column(this);
        page.addView(list);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
        read();
        new Thread(() -> {
            boolean ok = false;
            try {
                Countries.refresh(this);
                ok = true;
            } catch (IOException e) {
                Log.w("gpxwatch", e);
            }
            final boolean done = ok;
            handler.post(() -> {
                offline = !done;
                read();
                show();
            });
        }).start();
    }

    private void read() {
        try {
            all = Countries.known(this);
        } catch (IOException e) {
            Log.w("gpxwatch", e);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        refresh.run();
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresh);
    }

    private void show() {
        List<String> queue = DownloadService.all();
        StringBuilder now = new StringBuilder().append(offline).append(DownloadService.problem).append(queue);
        for (Countries.Country n : all) {
            n.here = Countries.here(this, n.code);
            now.append(' ').append(n.code).append(n.bytes).append(n.here);
        }
        space.setText(getString(R.string.phonespace, String.format(Locale.getDefault(), "%.1f", getFilesDir().getUsableSpace() / 1e9)));
        if (!now.toString().equals(shown)) {
            shown = now.toString();
            list.removeAllViews();
            if (DownloadService.problem != 0) {
                list.addView(note(getString(DownloadService.problem)), Ui.below(this, 12));
            }
            for (Countries.Country n : all) {
                list.addView(row(n.code, n.bytes, n.here, queue), Ui.below(this, 10));
            }
            if (offline) {
                list.addView(Ui.text(this, getString(R.string.offline), 14, R.color.quiet, false), Ui.below(this, 14));
            }
        }
        String code = DownloadService.current();
        TextView state = code == null ? null : (TextView) list.findViewWithTag(code);
        if (state != null) {
            state.setText(DownloadService.waiting ? getString(R.string.waitnet) : getString(R.string.percent, DownloadService.percent));
            ((ProgressBar) list.findViewWithTag("bar")).setProgress(DownloadService.percent);
        }
    }

    private View note(String words) {
        LinearLayout l = Ui.card(this);
        l.setBackground(Ui.shape(this, R.color.soft, 20));
        l.addView(Ui.text(this, words, 15, R.color.ink, false));
        return l;
    }

    private View row(final String code, final long bytes, boolean here, List<String> queue) {
        boolean first = !queue.isEmpty() && queue.get(0).equals(code), waits = queue.contains(code);
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.shape(this, R.color.card, 20));
        card.setPadding(dp(16), dp(12), dp(8), dp(12));
        LinearLayout line = Ui.row(this);
        LinearLayout words = Ui.column(this);
        words.addView(Ui.text(this, name(this, code), 16, R.color.ink, true));
        String size = getString(R.string.country, megabytes(bytes));
        TextView state = Ui.text(this, waits ? getString(R.string.queued) : here ? getString(R.string.countryhere, megabytes(bytes)) : size, 14,
                here ? R.color.accent : R.color.quiet, false);
        state.setTag(code);
        words.addView(state);
        if (code.equals(Countries.BORDERS)) {
            words.addView(Ui.text(this, getString(R.string.bordersabout), 13, R.color.quiet, false));
        }
        line.addView(words, Ui.share());
        View action = waits ? Ui.round(this, R.drawable.ic_close, R.string.stop, 0, v -> {
            DownloadService.cancel(code);
            show();
        }) : here ? Ui.round(this, R.drawable.ic_delete, R.string.remove, 0, v -> delete(code, bytes)) : Ui.round(this, R.drawable.ic_download, R.string.download, R.color.soft, v -> {
            download(this, code, bytes);
            show();
        });
        action.setContentDescription(getString(waits ? R.string.stop : here ? R.string.remove : R.string.download) + ", " + name(this, code));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(48), dp(48));
        p.gravity = Gravity.CENTER_VERTICAL;
        p.setMargins(dp(8), 0, dp(4), 0);
        line.addView(action, p);
        card.addView(line);
        if (first) {
            ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setTag("bar");
            bar.setMax(100);
            bar.setProgressDrawable(getDrawable(R.drawable.bar));
            LinearLayout.LayoutParams thin = new LinearLayout.LayoutParams(-1, dp(8));
            thin.setMargins(0, dp(10), dp(8), dp(2));
            card.addView(bar, thin);
        }
        return card;
    }

    private void delete(final String code, long bytes) {
        new AlertDialog.Builder(this).setTitle(getString(R.string.forget, name(this, code))).setMessage(getString(R.string.forgetabout, megabytes(bytes)))
                .setPositiveButton(R.string.remove, (d, w) -> {
                    Countries.delete(this, code);
                    MapShop.get(this).reload();
                    show();
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
