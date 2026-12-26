package fr.nicolas.gpxwatch;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONException;

/** Takes GPX files, shows the routes and whether the watch has them. */
public class MainActivity extends Activity {
    private static final int CHOOSE = 1;
    private static final int LOCATE = 1;
    private static final int[] DISTANCES = {5, 10, 15, 20, 25, 30, 40};  // km around a point
    private static final int[] MARGINS = {1, 2, 3, 5, 10, 15, 20};      // km on both sides of a route
    private static final int LARGEST = 40 * 1000 * 1000;    // bytes

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            show();
            handler.postDelayed(this, 1000);
        }
    };
    private LinearLayout list, maps;
    private volatile boolean stop;      // the download of a country
    private volatile int loading = -1;  // and its progress in percent, or -1
    private String loadingName;
    private String shownMaps = "";
    private TextView contact;
    private String shown = "";
    private int reading;
    private AlertDialog search;         // open while a place is chosen
    private static Places places;       // read when first needed

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(20), dp(16), dp(24));
        page.addView(text(getString(R.string.app), 26, R.color.ink, true));
        Button choose = button(R.string.choose, true);
        choose.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                startActivityForResult(i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), CHOOSE);
            }
        });
        page.addView(choose, below(16));
        Button draw = button(R.string.studio, false);
        draw.setTextSize(17);
        draw.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, StudioActivity.class));
            }
        });
        page.addView(draw, below(4));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        page.addView(list, below(8));
        page.addView(text(getString(R.string.maps), 20, R.color.ink, true), below(28));
        String builtIn = MapShop.get(this).builtIn();
        if (!builtIn.isEmpty()) {
            page.addView(text(getString(R.string.builtin, builtIn), 14, R.color.quiet, false), below(4));
        }
        maps = new LinearLayout(this);
        maps.setOrientation(LinearLayout.VERTICAL);
        maps.setBackground(shape(getColor(R.color.card), 14));
        maps.setPadding(dp(14), dp(8), dp(14), dp(8));
        page.addView(maps, below(10));
        contact = text("", 13, R.color.quiet, false);
        page.addView(contact, below(16));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 0);
        }
        if (state == null) {
            take(getIntent());
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        take(intent);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request == CHOOSE && result == RESULT_OK && data != null) {
            take(data);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        MapShop.get(this).reload();         // the maps may have been installed meanwhile
        if (Library.get(this).pending() || MapShop.get(this).pending()) {
            WatchService.start(this);
        }
        refresh.run();
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresh);
    }

    /** Adds the files that were shared, opened or chosen. */
    private void take(Intent intent) {
        List<Uri> files = new ArrayList<Uri>();
        if (intent == null || Intent.ACTION_MAIN.equals(intent.getAction())
                || (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            return;
        }
        ClipData clip = intent.getClipData();
        if (intent.getData() != null) {
            files.add(intent.getData());
        } else if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                if (clip.getItemAt(i).getUri() != null) {
                    files.add(clip.getItemAt(i).getUri());
                }
            }
        }
        if (files.isEmpty() && intent.getParcelableExtra(Intent.EXTRA_STREAM) instanceof Uri) {
            files.add((Uri) intent.getParcelableExtra(Intent.EXTRA_STREAM));
        }
        if (files.isEmpty() && intent.getAction() != null) {
            Toast.makeText(this, R.string.failed, Toast.LENGTH_LONG).show();
        }
        for (Uri file : files) {
            add(file);
        }
    }

    private void add(final Uri file) {
        reading++;
        show();
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    ok = read(file);
                } catch (IOException e) {
                    Log.w("gpxwatch", e);
                } catch (RuntimeException e) {      // other apps can hand over anything
                    Log.w("gpxwatch", e);
                } catch (OutOfMemoryError e) {
                    Log.w("gpxwatch", e);
                }
                final boolean done = ok;
                handler.post(new Runnable() {
                    @Override public void run() {
                        reading--;
                        if (!done) {
                            Toast.makeText(MainActivity.this, R.string.failed, Toast.LENGTH_LONG).show();
                        } else if (!isDestroyed()) {
                            WatchService.start(MainActivity.this);
                        }
                        show();
                    }
                });
            }
        }).start();
    }

    private boolean read(Uri file) throws IOException {
        if ("file".equals(file.getScheme())) {
            return false;                           // never this app's own files on behalf of another app
        }
        String name = "GPX";
        Cursor c = getContentResolver().query(file, null, null, null, null);
        if (c != null) {
            int column = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
            if (c.moveToFirst() && column >= 0 && c.getString(column) != null) {
                name = c.getString(column);
            }
            c.close();
        }
        InputStream in = getContentResolver().openInputStream(file);
        if (in == null) {
            return false;
        }
        byte[] b = Library.bytes(in);
        if (b.length > LARGEST) {
            return false;
        }
        Library.get(this).add(Route.read(new ByteArrayInputStream(b), name, MapShop.get(this)));
        return true;
    }

    /** Draws the list again when something changed. */
    private void show() {
        final Library library = Library.get(this);
        StringBuilder now = new StringBuilder().append(reading > 0).append(MapShop.get(this).pending()).append(WatchService.portTaken).append(library.active()).append(library.knows(false));
        List<Library.Entry> all = library.all();
        for (Library.Entry e : all) {
            now.append(' ').append(e.id).append(e.map).append(e.slope).append(e.sentTo).append(e.progress);
        }
        contact.setText(library.lastCall == 0 ? getString(R.string.nocall) : getString(R.string.lastcall,
                DateUtils.formatDateTime(this, library.lastCall, DateUtils.FORMAT_SHOW_TIME)));
        showMaps(library);
        if (now.toString().equals(shown)) {
            return;
        }
        shown = now.toString();
        list.removeAllViews();
        if (WatchService.portTaken) {
            list.addView(text(getString(R.string.port), 15, R.color.ink, true), below(12));
        }
        if (reading > 0) {
            list.addView(text(getString(R.string.reading), 15, R.color.quiet, false), below(12));
        } else if (all.isEmpty()) {
            list.addView(text(getString(R.string.empty), 16, R.color.quiet, false), below(12));
        }
        if (library.pending() || MapShop.get(this).pending()) {
            list.addView(text(getString(R.string.help), 15, R.color.ink, false), below(12));
        }
        for (Library.Entry e : all) {
            list.addView(card(e, library), below(12));
        }
    }

    /** The departments: a short list of those on the watch, or all of them. */
    private void showMaps(final Library library) {
        final MapShop shop = MapShop.get(this);
        if (!shop.installed()) {
            if (!shownMaps.equals("none")) {
                shownMaps = "none";
                maps.removeAllViews();
                maps.addView(text(getString(R.string.nomaps), 15, R.color.ink, false));
            }
            return;
        }
        double speed = shop.speed();
        long left = shop.bytesLeft(), used = shop.chosenBytes();
        String total = getString(R.string.room, Math.max(0, MapShop.ROOM - used) / 1e6, used / 1e6, MapShop.ROOM / 1e6);
        if (shop.isFull()) {
            total += "\n" + getString(R.string.full);
        } else if (left > 0 && speed > 0) {
            total += "\n" + getString(R.string.speed, speed / 1000, Math.max(1, Math.round(left / speed / 60)));
        } else if (shop.pending()) {
            total += "\n" + getString(R.string.waiting);
        }
        if (loading >= 0) {
            total += "\n" + getString(R.string.loading, loadingName, loading);
        }
        // rebuild the rows only when other ones must be shown, so that a switch never disappears under a finger
        StringBuilder now = new StringBuilder().append(loading >= 0);
        for (MapShop.Area a : shop.all()) {
            now.append(' ').append(a.chosen).append(a.percent >= 0);
        }
        for (MapShop.Zone z : shop.zones()) {
            now.append(' ').append(z.number).append(z.chosen());
        }
        if (now.toString().equals(shownMaps)) {
            for (MapShop.Area a : shop.all()) {
                TextView t = maps.findViewWithTag(a.code);
                if (t != null) {
                    describe(t, a);
                }
            }
            for (MapShop.Zone z : shop.zones()) {
                TextView t = maps.findViewWithTag("zone" + z.number);
                if (t != null) {
                    describe(t, z);
                }
            }
            ((TextView) maps.findViewWithTag("total")).setText(total);
            ((ProgressBar) maps.findViewWithTag("bar")).setProgress((int) (100 * used / MapShop.ROOM));
            return;
        }
        shownMaps = now.toString();
        maps.removeAllViews();
        TextView sum = text(total, 15, R.color.ink, false);
        sum.setTag("total");
        maps.addView(sum, below(4));
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setTag("bar");
        bar.setMax(100);
        bar.setProgress((int) (100 * used / MapShop.ROOM));
        maps.addView(bar);
        for (final MapShop.Zone z : shop.zones()) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, dp(6));
            LinearLayout words = new LinearLayout(this);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(text(getString(z.lat.length > 1 ? R.string.trackname : R.string.zonename, z.name, z.km), 16, R.color.ink, false));
            TextView state = text("", 13, R.color.quiet, false);
            state.setTag("zone" + z.number);
            describe(state, z);
            words.addView(state);
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            if (z.chosen()) {
                Button remove = button(R.string.remove, false);
                remove.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        shop.remove(z);
                        if (shop.pending()) {
                            WatchService.start(MainActivity.this);
                        }
                        show();
                    }
                });
                row.addView(remove);
            }
            maps.addView(row);
        }
        for (final MapShop.Area a : shop.all()) {
            if (!a.chosen && a.percent < 0) {
                continue;                   // whole departments can't be added any more, but those from before can go
            }
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, dp(6));
            LinearLayout words = new LinearLayout(this);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(text(a.name + " (" + a.code + ")", 16, R.color.ink, false));
            TextView state = text("", 13, R.color.quiet, false);
            state.setTag(a.code);
            describe(state, a);
            words.addView(state);
            row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            Switch on = new Switch(this);
            on.setChecked(a.chosen);
            on.setContentDescription(a.name);
            on.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton v, boolean checked) {
                    if (!shop.choose(a, checked)) {
                        Toast.makeText(MainActivity.this, R.string.noroom, Toast.LENGTH_LONG).show();
                    } else if (shop.pending()) {
                        WatchService.start(MainActivity.this);
                    }
                    shownMaps = "";
                    show();
                }
            });
            row.addView(on);
            maps.addView(row);
        }
        Button zone = button(R.string.zone, false);
        zone.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                choosePlace();
            }
        });
        maps.addView(zone);
        Button track = button(R.string.track, false);
        track.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                chooseRoute();
            }
        });
        maps.addView(track);
        Button other = button(loading >= 0 ? R.string.stop : R.string.countries, false);
        other.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (loading >= 0) {
                    stop = true;
                } else {
                    showCountries();
                }
            }
        });
        maps.addView(other);
    }

    /** Lists the countries whose maps can be downloaded. */
    private void showCountries() {
        Toast.makeText(this, R.string.asking, Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                List<Countries.Country> l = null;
                try {
                    l = Countries.offered(MainActivity.this);
                } catch (IOException e) {
                    Log.w("gpxwatch", e);
                }
                final List<Countries.Country> all = l;
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (isDestroyed()) {
                            return;
                        }
                        if (all == null || all.isEmpty()) {
                            Toast.makeText(MainActivity.this, all == null ? R.string.offline : R.string.nocountry, Toast.LENGTH_LONG).show();
                        } else {
                            offerCountries(all);
                        }
                    }
                });
            }
        }).start();
    }

    private void offerCountries(final List<Countries.Country> all) {
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = getString(all.get(i).here ? R.string.countryhere : R.string.country, all.get(i).name, all.get(i).bytes / 1000000);
        }
        new AlertDialog.Builder(this).setTitle(R.string.countries).setItems(names, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int i) {
                final Countries.Country c = all.get(i);
                if (!c.here) {
                    download(c);
                    return;
                }
                new AlertDialog.Builder(MainActivity.this).setMessage(getString(R.string.forget, c.name))
                        .setPositiveButton(R.string.remove, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                Countries.delete(MainActivity.this, c.code);
                                MapShop.get(MainActivity.this).reload();
                                show();
                            }
                        }).setNegativeButton(R.string.cancel, null).show();
            }
        }).setNegativeButton(R.string.cancel, null).show();
    }

    private void download(final Countries.Country c) {
        stop = false;
        loading = 0;
        loadingName = c.name;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        show();
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    Countries.download(MainActivity.this, c, new Countries.Progress() {
                        @Override public boolean at(long bytes) {
                            loading = (int) (100 * bytes / Math.max(1, c.bytes));
                            return !stop;
                        }
                    });
                    ok = true;
                } catch (IOException e) {
                    Log.w("gpxwatch", e);
                }
                final boolean done = ok;
                handler.post(new Runnable() {
                    @Override public void run() {
                        loading = -1;
                        MapShop.get(MainActivity.this).reload();
                        if (!isDestroyed()) {
                            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                            if (!done) {
                                Toast.makeText(MainActivity.this, R.string.broken, Toast.LENGTH_LONG).show();
                            }
                            show();
                        }
                    }
                });
            }
        }).start();
    }

    /** Asks which route a zone follows. */
    private void chooseRoute() {
        final List<Library.Entry> all = Library.get(this).all();
        if (all.isEmpty()) {
            Toast.makeText(this, R.string.noroute, Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = all.get(i).name;
        }
        new AlertDialog.Builder(this).setTitle(R.string.track).setItems(names, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int i) {
                along(all.get(i));
            }
        }).setNegativeButton(R.string.cancel, null).show();
    }

    private void along(Library.Entry e) {
        try {
            double[][] p = e.places(250);
            chooseDistance(e.name, p[0], p[1]);
        } catch (JSONException x) {
            throw new IllegalStateException(x);     // checked when the route was read
        }
    }

    /** Asks for the middle of a zone: a town, coordinates or where the phone is. */
    private void choosePlace() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), 0);
        final EditText input = new EditText(this);
        input.setHint(R.string.place);
        input.setSingleLine(true);
        box.addView(input);
        Button here = button(R.string.here, false);
        here.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                locate(true);
            }
        });
        box.addView(here);
        final LinearLayout found = new LinearLayout(this);
        found.setOrientation(LinearLayout.VERTICAL);
        box.addView(found);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                found.removeAllViews();
                if (places == null) {
                    return;                 // still being read; the text is looked up again afterwards
                }
                for (final Places.Place p : places.find(s.toString(), 8)) {
                    TextView t = text(p.department == null ? p.name : p.name + " (" + p.department + ")", 17, R.color.ink, false);
                    t.setPadding(dp(4), dp(11), dp(4), dp(11));
                    t.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            chooseDistance(p.name, new double[] {p.lat}, new double[] {p.lon});
                        }
                    });
                    found.addView(t);
                }
            }
        });
        search = new AlertDialog.Builder(this).setTitle(R.string.zone).setView(scroll).setNegativeButton(R.string.cancel, null).show();
        if (places == null) {
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        final Places p = new Places(getAssets().open("places.txt"));
                        handler.post(new Runnable() {
                            @Override public void run() {
                                places = p;
                                input.setText(input.getText());
                                input.setSelection(input.length());
                            }
                        });
                    } catch (IOException e) {
                        Log.w("gpxwatch", e);
                    }
                }
            }).start();
        }
    }

    /** Finds out where the phone is, after asking for permission if it may still be asked for. */
    private void locate(boolean ask) {
        boolean fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!fine && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            if (ask) {
                requestPermissions(new String[] {Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATE);
            } else {
                Toast.makeText(this, R.string.nohere, Toast.LENGTH_LONG).show();
            }
            return;
        }
        final LocationManager m = (LocationManager) getSystemService(LOCATION_SERVICE);
        Location best = null;
        for (String p : m.getProviders(true)) {
            Location l = m.getLastKnownLocation(p);
            if (l != null && (best == null || l.getTime() > best.getTime())) {
                best = l;
            }
        }
        if (best != null && System.currentTimeMillis() - best.getTime() < 10 * 60 * 1000) {
            chooseDistance(getString(R.string.herename), new double[] {best.getLatitude()}, new double[] {best.getLongitude()});
            return;
        }
        List<String> on = m.getProviders(true);
        String provider = on.contains(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER
                : fine && on.contains(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null;
        if (provider == null) {
            Toast.makeText(this, R.string.nohere, Toast.LENGTH_LONG).show();
            return;
        }
        final boolean[] done = {false};
        final LocationListener listener = new LocationListener() {
            @Override public void onLocationChanged(Location l) {
                m.removeUpdates(this);
                if (!done[0] && !isDestroyed()) {
                    done[0] = true;
                    chooseDistance(getString(R.string.herename), new double[] {l.getLatitude()}, new double[] {l.getLongitude()});
                }
            }
            @Override public void onProviderEnabled(String p) { }
            @Override public void onProviderDisabled(String p) { }
            @Override public void onStatusChanged(String p, int status, Bundle extras) { }
        };
        m.requestLocationUpdates(provider, 0, 0, listener, Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                m.removeUpdates(listener);
                if (!done[0] && !isDestroyed()) {
                    done[0] = true;
                    Toast.makeText(MainActivity.this, R.string.nohere, Toast.LENGTH_LONG).show();
                }
            }
        }, 20000);
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (request == LOCATE) {
            locate(false);
        }
    }

    /** Shows how large the zone would be for some distances, and adds the one that is tapped. */
    private void chooseDistance(final String name, final double[] lat, final double[] lon) {
        if (search != null) {
            search.dismiss();
            search = null;
        }
        Toast.makeText(this, R.string.measuring, Toast.LENGTH_SHORT).show();
        final MapShop shop = MapShop.get(this);
        new Thread(new Runnable() {
            @Override public void run() {
                final List<MapShop.Zone> zones = new ArrayList<MapShop.Zone>();
                boolean known = false;
                try {
                    for (int km : lat.length > 1 ? MARGINS : DISTANCES) {
                        MapShop.Zone z = shop.measure(name, lat, lon, km);
                        known |= z.builtIn;
                        if (!z.parts.isEmpty() && (z.bytes() <= MapShop.ROOM || zones.isEmpty())) {
                            zones.add(z);
                        }
                    }
                } catch (IOException e) {
                    Log.w("gpxwatch", e);
                } catch (JSONException e) {
                    Log.w("gpxwatch", e);
                }
                final boolean builtIn = known;
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (!isDestroyed()) {
                            offer(name, zones, builtIn);
                        }
                    }
                });
            }
        }).start();
    }

    private void offer(String name, final List<MapShop.Zone> zones, boolean builtIn) {
        if (zones.isEmpty()) {
            Toast.makeText(this, builtIn ? R.string.already : R.string.outside, Toast.LENGTH_LONG).show();
            return;
        }
        final MapShop shop = MapShop.get(this);
        String[] options = new String[zones.size()];
        for (int i = 0; i < options.length; i++) {
            long bytes = zones.get(i).bytes(), left = MapShop.ROOM - shop.chosenBytes() - bytes;
            options[i] = left < 0 ? getString(R.string.toolarge, zones.get(i).km, bytes / 1e6)
                    : getString(R.string.option, zones.get(i).km, bytes / 1e6, left / 1e6);
        }
        new AlertDialog.Builder(this).setTitle(getString(zones.get(0).lat.length > 1 ? R.string.margin : R.string.distance, name)).setItems(options, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int i) {
                if (shop.add(zones.get(i))) {
                    WatchService.start(MainActivity.this);
                } else {
                    Toast.makeText(MainActivity.this, R.string.noroom, Toast.LENGTH_LONG).show();
                }
                show();
            }
        }).setNegativeButton(R.string.cancel, null).show();
    }

    /** Size of a department and how much of it is on the watch. */
    private void describe(TextView t, MapShop.Area a) {
        describe(t, a.bytes, a.chosen, a.percent, a.cable);
    }

    private void describe(TextView t, MapShop.Zone z) {
        describe(t, z.bytes(), z.chosen(), z.percent(), false);
    }

    private void describe(TextView t, long bytes, boolean chosen, int percent, boolean cable) {
        String size = String.format(Locale.getDefault(), "%.1f", bytes / 1e6) + " " + getString(R.string.mb);
        if (!chosen) {
            t.setText(percent >= 0 ? getString(R.string.removing) : cable ? size + " · " + getString(R.string.cable) : size);
        } else {
            t.setText(size + " · " + (percent >= 100 ? getString(R.string.sent) : percent >= 0 ? percent + " %" : getString(R.string.waiting)));
        }
        t.setTextColor(getColor(chosen && percent >= 100 ? R.color.accent : R.color.quiet));
    }

    private View card(final Library.Entry e, final Library library) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(6));
        card.setBackground(shape(getColor(R.color.card), 14));
        card.addView(text(e.name, 18, R.color.ink, true));
        String km = String.format(Locale.getDefault(), "%.1f", e.length / 1000.0);
        card.addView(text(getString(R.string.details, km, e.up, e.climbs, e.turns), 14, R.color.quiet, false));
        card.addView(new RouteView(this, e), new LinearLayout.LayoutParams(-1, dp(190)));
        final boolean active = library.active() == e.id;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (active) {
            card.addView(text(getString(R.string.active), 14, R.color.accent, true), below(6));
        } else {
            Button use = button(R.string.use, true);
            use.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    library.activate(e.id);
                    WatchService.start(MainActivity.this);
                    show();
                }
            });
            card.addView(use, below(6));
        }
        row.addView(screen(e, library, true), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(screen(e, library, false), new LinearLayout.LayoutParams(0, -2, 1));
        if (active) {
            card.addView(row);
        }
        row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Button zone = button(R.string.zonehere, false);
        zone.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                along(e);
            }
        });
        row.addView(zone, new LinearLayout.LayoutParams(0, -2, 1));
        if (!e.sentTo.isEmpty()) {
            Button again = button(R.string.again, false);
            again.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    library.setSent(e.id, null);
                    WatchService.start(MainActivity.this);
                    show();
                }
            });
            row.addView(again);
        }
        Button remove = button(R.string.remove, false);
        remove.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                library.remove(e.id);
                show();
            }
        });
        row.addView(remove);
        card.addView(row);
        return card;
    }

    /** The switch for one of the two screens on the watch, and whether the route is there. */
    private View screen(final Library.Entry e, final Library library, final boolean map) {
        boolean wanted = map ? e.map : e.slope, there = library.there(e, map);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        CheckBox on = new CheckBox(this);
        on.setText(map ? R.string.onmap : R.string.onslope);
        on.setTextColor(getColor(R.color.ink));
        on.setTextSize(16);
        on.setChecked(wanted);
        on.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean checked) {
                library.setFor(e.id, map ? checked : e.map, map ? e.slope : checked);
                WatchService.start(MainActivity.this);
                show();
            }
        });
        box.addView(on);
        String state = !wanted ? getString(R.string.notthere) : there ? getString(R.string.sent)
                : !map && !library.knows(false) ? getString(R.string.nofield)
                : e.progress > 0 && e.progress < 100 ? getString(R.string.sending, e.progress) : getString(R.string.waiting);
        TextView t = text(state, 13, there ? R.color.accent : R.color.quiet, false);
        t.setPadding(dp(8), 0, dp(4), dp(4));
        box.addView(t);
        return box;
    }

    private Button button(int label, boolean strong) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(strong ? 17 : 14);
        b.setTextColor(getColor(strong ? R.color.card : R.color.accent));
        if (strong) {
            b.setBackground(shape(getColor(R.color.accent), 26));
        }
        return b;
    }

    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(getColor(color));
        t.setLineSpacing(0, 1.15f);
        if (bold) {
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        return t;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private LinearLayout.LayoutParams below(int space) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(space);
        return p;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
