package fr.nicolas.gpxwatch;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/** One route on the whole screen: the map to move and zoom, and the heights to follow with a finger. */
public class MapActivity extends Activity {
    private static final String ID = "id";
    private MapView map;

    static void open(Context c, int id) {
        c.startActivity(new Intent(c, MapActivity.class).putExtra(ID, id));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Library.Entry e = null;
        for (Library.Entry x : Library.get(this).all()) {
            if (x.id == getIntent().getIntExtra(ID, 0)) {
                e = x;
            }
        }
        if (e == null) {
            finish();                               // it was removed meanwhile
            return;
        }
        final Track track = new Track(e);
        FrameLayout page = new FrameLayout(this);
        map = new MapView(this, e, track, true);
        page.addView(map);

        LinearLayout bar = Ui.row(this);
        bar.addView(Ui.round(this, R.drawable.ic_back, R.string.back, R.color.card, new View.OnClickListener() {
            @Override public void onClick(View v) {
                finish();
            }
        }), new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView name = Ui.text(this, e.name, 16, R.color.ink, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setPadding(dp(18), 0, dp(18), 0);
        name.setBackground(Ui.shape(this, R.color.card, 24));
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(-2, dp(48));
        beside.leftMargin = dp(8);
        bar.addView(name, beside);
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        top.setMargins(dp(12), dp(12), dp(12), 0);
        page.addView(bar, top);

        LinearLayout tools = Ui.column(this);
        tools.addView(Ui.round(this, R.drawable.ic_fit, R.string.fit, R.color.card, new View.OnClickListener() {
            @Override public void onClick(View v) {
                map.fit();
            }
        }), new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(dp(48), dp(48));
        under.topMargin = dp(8);
        tools.addView(Ui.round(this, R.drawable.ic_contrast, R.string.contrast, R.color.card, new View.OnClickListener() {
            @Override public void onClick(View v) {
                map.setNight(!map.isNight());
            }
        }), under);
        FrameLayout.LayoutParams right = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        right.setMargins(0, dp(72), dp(12), 0);
        page.addView(tools, right);

        LinearLayout panel = Ui.column(this);
        panel.setBackground(Ui.shape(this, R.color.card, 20));
        panel.setPadding(dp(14), dp(12), dp(12), dp(6));
        panel.setClickable(true);                   // a touch beside the profile must not move the map
        panel.addView(Ui.text(this, getString(R.string.summary, km(track.length), e.up), 16, R.color.ink, true));
        final TextView here = Ui.text(this, getString(R.string.follow), 14, R.color.quiet, false);
        panel.addView(here);
        ProfileView profile = new ProfileView(this, track);
        profile.listen(new ProfileView.Listener() {
            @Override public void at(double metres) {
                here.setText(getString(R.string.at, km(metres), Math.round(track.heightAt(metres)), String.format(Locale.getDefault(), "%+d", Math.round(track.gradeAt(metres)))));
                map.setCursor(metres);
            }
        });
        panel.addView(profile, new LinearLayout.LayoutParams(-1, dp(104)));
        FrameLayout.LayoutParams low = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        low.setMargins(dp(12), 0, dp(12), dp(12));
        page.addView(panel, low);
        map.pad(28, 84, 28, 226);
        setContentView(page);
    }

    static String km(double metres) {
        return String.format(Locale.getDefault(), "%.1f", metres / 1000);
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
