package fr.nicolas.gpxwatch;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The pieces that the screens are made of. */
final class Ui {
    private Ui() { }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static boolean night(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** A round number of kilometres, at least this many: 1, 2, 5, 10 ... */
    static int step(double least) {
        int s = 1;
        while (s < least) {
            s = ("" + s).startsWith("2") ? s / 2 * 5 : s * 2;
        }
        return s;
    }

    static TextView text(Context c, String s, float size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(c.getColor(color));
        t.setLineSpacing(0, 1.12f);
        if (bold) {
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        return t;
    }

    static GradientDrawable shape(Context c, int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(c.getColor(color));
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    /** A background that answers a touch; color 0 for none. */
    static Drawable touchable(Context c, int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(c.getColor(R.color.ripple)), color == 0 ? null : shape(c, color, radius), shape(c, R.color.ink, radius));
    }

    static ImageView icon(Context c, int image, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(image);
        v.setImageTintList(ColorStateList.valueOf(c.getColor(color)));
        v.setScaleType(ImageView.ScaleType.CENTER);
        return v;
    }

    /** A round button with only a picture, 48 dp wide. */
    static ImageView round(Context c, int image, int label, int background, View.OnClickListener action) {
        ImageView v = icon(c, image, R.color.ink);
        v.setContentDescription(c.getString(label));
        v.setBackground(touchable(c, background, 24));
        v.setOnClickListener(action);
        return v;
    }

    /** A button with a picture before its text; strong ones are for what a screen is mostly for. */
    static LinearLayout button(Context c, int image, int label, boolean strong, View.OnClickListener action) {
        int color = strong ? R.color.onaccent : R.color.accent;
        LinearLayout b = new LinearLayout(c);
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(dp(c, 50));
        b.setPadding(dp(c, 18), dp(c, 8), dp(c, 22), dp(c, 8));
        b.setBackground(touchable(c, strong ? R.color.accent : R.color.soft, 25));
        b.addView(icon(c, image, color));
        TextView t = text(c, c.getString(label), 16, color, true);
        t.setPadding(dp(c, 10), 0, 0, 0);
        b.addView(t);
        b.setOnClickListener(action);
        role(b);
        return b;
    }

    /** A small button with its text under the picture; several of them stand side by side. */
    static LinearLayout action(Context c, int image, int label, View.OnClickListener action) {
        LinearLayout b = new LinearLayout(c);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 2), dp(c, 9), dp(c, 2), dp(c, 9));
        b.setBackground(touchable(c, 0, 14));
        b.addView(icon(c, image, R.color.accent));
        TextView t = text(c, c.getString(label), 13, R.color.ink, false);
        t.setPadding(0, dp(c, 4), 0, 0);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        b.addView(t);
        b.setOnClickListener(action);
        role(b);
        return b;
    }

    /** For the screen reader: this is a button. */
    static void role(View v) {
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setBackground(shape(c, R.color.card, 20));
        l.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        return l;
    }

    static LinearLayout.LayoutParams below(Context c, int space) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(c, space);
        return p;
    }

    /** An equal part of a row. */
    static LinearLayout.LayoutParams share() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    /** Cuts the corners off a view. */
    static void roundCorners(View v, final int radius) {
        v.setBackground(shape(v.getContext(), R.color.soft, radius));
        v.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        v.setClipToOutline(true);
    }

    /** A choice from the bottom of the screen: rows of picture, title, explanation (0 for none), and what each does. */
    static void sheet(Activity a, int title, int[][] rows, final Runnable... actions) {
        final Dialog d = new Dialog(a, R.style.Sheet);
        LinearLayout l = column(a);
        l.setBackground(shape(a, R.color.card, 26));
        l.setPadding(dp(a, 12), dp(a, 20), dp(a, 12), dp(a, 14));
        TextView head = text(a, a.getString(title), 20, R.color.ink, true);
        head.setPadding(dp(a, 12), 0, dp(a, 12), dp(a, 8));
        l.addView(head);
        for (int i = 0; i < rows.length; i++) {
            final Runnable action = actions[i];
            LinearLayout r = row(a);
            r.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 12));
            r.setBackground(touchable(a, 0, 16));
            ImageView v = icon(a, rows[i][0], R.color.accent);
            v.setBackground(shape(a, R.color.soft, 22));
            r.addView(v, new LinearLayout.LayoutParams(dp(a, 44), dp(a, 44)));
            LinearLayout words = column(a);
            words.setPadding(dp(a, 14), 0, 0, 0);
            words.addView(text(a, a.getString(rows[i][1]), 16, R.color.ink, true));
            if (rows[i][2] != 0) {
                words.addView(text(a, a.getString(rows[i][2]), 14, R.color.quiet, false));
            }
            r.addView(words, share());
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View w) {
                    d.dismiss();
                    action.run();
                }
            });
            role(r);
            l.addView(r);
        }
        d.setContentView(l);
        Window w = d.getWindow();
        w.setGravity(Gravity.BOTTOM);
        w.setLayout(-1, -2);
        d.show();
    }
}
