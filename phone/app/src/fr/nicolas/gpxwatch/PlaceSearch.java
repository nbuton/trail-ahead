package fr.nicolas.gpxwatch;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Asks for a place: a town, coordinates, the position of the phone, and where a route is planned also an address or a tap on the map. */
final class PlaceSearch {
    interface Picked {
        void place(Places.Place p);
    }

    private static Places places;                   // read when first needed
    private static String placesOf = "";            // and again when other countries are on the phone
    private final Activity activity;
    private final Picked picked;
    private final boolean addresses;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final EditText input;
    private final LinearLayout found;
    private final AlertDialog dialog;
    private int asked;                              // the number of the last question for an address

    /** onMap is what the button "On the map" does; null leaves it out, together with the addresses. */
    static void show(Activity a, int title, Runnable here, Runnable onMap, Picked picked) {
        new PlaceSearch(a, title, here, onMap, picked);
    }

    private PlaceSearch(final Activity a, int title, final Runnable here, final Runnable onMap, Picked picked) {
        activity = a;
        this.picked = picked;
        addresses = onMap != null;
        LinearLayout box = Ui.column(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 12), Ui.dp(a, 20), 0);
        input = new EditText(a);
        input.setHint(addresses ? R.string.address : R.string.place);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        box.addView(input);
        box.addView(Ui.button(a, R.drawable.ic_here, R.string.here, false, v -> leave(here)), Ui.below(a, 10));
        if (addresses) {
            box.addView(Ui.button(a, R.drawable.ic_map, R.string.onthemap, false, v -> leave(onMap)), Ui.below(a, 8));
            input.setOnEditorActionListener((v, action, event) -> {
                ask();
                return true;
            });
        }
        found = Ui.column(a);
        box.addView(found);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int from, int n, int after) { }
            @Override public void onTextChanged(CharSequence s, int from, int before, int n) { }
            @Override public void afterTextChanged(Editable s) {
                look();
            }
        });
        dialog = new AlertDialog.Builder(a).setTitle(title).setView(scroll).setNegativeButton(R.string.cancel, null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        final List<File> countries = Countries.folders(a);
        if (places == null || !placesOf.equals(countries.toString())) {
            new Thread(() -> {
                try {
                    final Places p = new Places(a.getAssets().open("places.txt"));
                    for (File country : countries) {
                        InputStream in = Countries.file(country, "places.json");
                        if (in != null) {
                            p.add(in, country.getName());
                        }
                    }
                    handler.post(() -> {
                        places = p;
                        placesOf = countries.toString();
                        look();
                    });
                } catch (IOException e) {
                    Log.w("gpxwatch", e);
                }
            }).start();
        }
    }

    private void leave(Runnable next) {
        dialog.dismiss();
        next.run();
    }

    /** Lists the towns for what is typed, and the way to an address. */
    private void look() {
        asked++;
        found.removeAllViews();
        String text = input.getText().toString();
        if (places != null) {                       // else they are still being read, and this is called again
            list(places.find(text, addresses ? 5 : 8));
        }
        if (addresses && text.trim().length() >= 3) {
            found.addView(Ui.button(activity, R.drawable.ic_search, R.string.askaddress, false, v -> ask()), Ui.below(activity, 8));
        }
    }

    private void list(List<Places.Place> l) {
        for (final Places.Place p : l) {
            TextView t = Ui.text(activity, p.department == null ? p.name : p.name + " (" + p.department + ")", 17, R.color.ink, false);
            t.setPadding(Ui.dp(activity, 4), Ui.dp(activity, 11), Ui.dp(activity, 4), Ui.dp(activity, 11));
            t.setBackground(Ui.touchable(activity, 0, 10));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dialog.dismiss();
                    picked.place(p);
                }
            });
            Ui.role(t);
            found.addView(t);
        }
    }

    /** Looks an address up on the internet; only when it is asked for. */
    private void ask() {
        final String text = input.getText().toString().trim();
        if (text.length() < 3) {
            return;
        }
        final int number = ++asked;
        found.removeAllViews();
        say(R.string.askingaddress);
        new Thread(() -> {
            List<Places.Place> l = null;
            try {
                l = Addresses.find(text);
            } catch (IOException e) {
                Log.w("gpxwatch", e);
            }
            final List<Places.Place> all = l;
            handler.post(() -> {
                if (number != asked || !dialog.isShowing()) {
                    return;                         // something else was typed meanwhile
                }
                found.removeAllViews();
                if (all == null || all.isEmpty()) {
                    say(all == null ? R.string.noaddressnet : R.string.noaddress);
                } else {
                    list(all);
                }
            });
        }).start();
    }

    private void say(int words) {
        found.addView(Ui.text(activity, activity.getString(words), 15, R.color.quiet, false), Ui.below(activity, 12));
    }
}
