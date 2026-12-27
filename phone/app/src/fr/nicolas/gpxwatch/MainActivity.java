package fr.nicolas.gpxwatch;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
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
import android.text.InputFilter;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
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

/** Two pages: the routes and whether the watch has them, and the zones of the map on the watch. Takes GPX files too. */
public class MainActivity extends Activity {
    private static final int CHOOSE = 1;
    private static final int LOCATE = 1;
    private static final int[] DISTANCES = {5, 10, 15, 20, 25, 30, 40};  // km around a point
    private static final int[] MARGINS = {1, 2, 3, 5, 10, 15, 20};      // km on both sides of a route
    private static final int LARGEST = 40 * 1000 * 1000;    // bytes

    private static final int ROUTES = 0, MAPS = 1;          // the pages

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            show();
            handler.postDelayed(this, 1000);
        }
    };
    private final ScrollView[] pages = new ScrollView[2];
    private final LinearLayout[] tabs = new LinearLayout[2];
    private int page;
    private LinearLayout list, maps, banners;
    private TextView contact;
    private final List<RouteCard> cards = new ArrayList<RouteCard>();
    private int open;                   // the route that shows its details, or 0: never more than one
    private int newest;                 // the last route that was added, to open the next one
    private volatile boolean stop;      // the download of a country
    private volatile int loading = -1;  // and its progress in percent, or -1
    private String loadingName;
    private String shownMaps = "";
    private String shown = "";
    private int reading;
    private AlertDialog search;         // open while a place is chosen
    private static Places places;       // read when first needed

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout screen = Ui.column(this);
        FrameLayout middle = new FrameLayout(this);
        screen.addView(middle, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout routes = page(ROUTES, R.string.routes);
        contact = Ui.text(this, "", 14, R.color.quiet, false);
        routes.addView(contact, Ui.below(this, 2));
        banners = Ui.column(this);
        routes.addView(banners);
        list = Ui.column(this);
        routes.addView(list);

        LinearLayout second = page(MAPS, R.string.maps);
        second.addView(Ui.text(this, getString(R.string.mapshelp), 14, R.color.quiet, false), Ui.below(this, 2));
        maps = Ui.column(this);
        second.addView(maps);
        String builtIn = MapShop.get(this).builtIn();
        if (!builtIn.isEmpty()) {
            LinearLayout card = Ui.card(this);
            card.addView(Ui.text(this, getString(R.string.builtin), 16, R.color.ink, true));
            card.addView(Ui.text(this, builtIn, 14, R.color.quiet, false), Ui.below(this, 4));
            second.addView(card, Ui.below(this, 12));
        }
        middle.addView(pages[ROUTES]);
        middle.addView(pages[MAPS]);

        LinearLayout add = Ui.button(this, R.drawable.ic_add, R.string.add, true, v -> add());
        add.setElevation(dp(4));
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(-2, dp(54), Gravity.BOTTOM | Gravity.RIGHT);
        corner.setMargins(0, 0, dp(16), dp(16));
        middle.addView(add, corner);

        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(getColor(R.color.card));
        bar.setPadding(dp(24), dp(6), dp(24), dp(6));
        bar.addView(tab(ROUTES, R.drawable.ic_route, R.string.routes), Ui.share());
        bar.addView(tab(MAPS, R.drawable.ic_map, R.string.maps), Ui.share());
        screen.addView(bar);
        setContentView(screen);

        List<Library.Entry> all = Library.get(this).all();
        newest = all.isEmpty() ? 0 : all.get(0).id;
        if (state != null) {
            open = state.getInt("open");
            newest = state.getInt("newest");
        }
        turnTo(state == null ? ROUTES : state.getInt("page"));
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 0);
        }
        if (state == null) {
            take(getIntent());
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("open", open);
        state.putInt("newest", newest);
        state.putInt("page", page);
    }

    /** An empty page with its title. */
    private LinearLayout page(int number, int title) {
        LinearLayout l = Ui.column(this);
        l.setPadding(dp(16), dp(20), dp(16), dp(92));       // the button to add something never covers the end
        l.addView(Ui.text(this, getString(title), 28, R.color.ink, true));
        pages[number] = new ScrollView(this);
        pages[number].setVerticalScrollBarEnabled(false);
        pages[number].addView(l);
        return l;
    }

    private View tab(final int number, int image, int label) {
        LinearLayout l = Ui.column(this);
        l.setGravity(Gravity.CENTER);
        l.addView(Ui.icon(this, image, R.color.ink), new LinearLayout.LayoutParams(dp(64), dp(32)));
        l.addView(Ui.text(this, getString(label), 13, R.color.ink, true), new LinearLayout.LayoutParams(-2, -2));
        l.setOnClickListener(v -> turnTo(number));
        Ui.role(l);
        tabs[number] = l;
        return l;
    }

    private void turnTo(int number) {
        page = number;
        for (int i = 0; i < pages.length; i++) {
            boolean on = i == number;
            pages[i].setVisibility(on ? View.VISIBLE : View.GONE);
            tabs[i].setSelected(on);
            ImageView image = (ImageView) tabs[i].getChildAt(0);
            image.setBackground(on ? Ui.shape(this, R.color.soft, 16) : null);
            image.setImageTintList(ColorStateList.valueOf(getColor(on ? R.color.accent : R.color.quiet)));
            ((TextView) tabs[i].getChildAt(1)).setTextColor(getColor(on ? R.color.ink : R.color.quiet));
        }
    }

    /** Asks what to add to the page that is shown. */
    private void add() {
        if (page == ROUTES) {
            Ui.sheet(this, R.string.addroute, new int[][] {{R.drawable.ic_file, R.string.choose, R.string.chooseabout}, {R.drawable.ic_edit, R.string.studio, R.string.studioabout}},
                    this::chooseFile, () -> startActivity(new Intent(this, StudioActivity.class)));
        } else if (!MapShop.get(this).installed()) {
            Ui.sheet(this, R.string.addzone, new int[][] {{R.drawable.ic_download, R.string.countries, R.string.countriesabout}}, this::showCountries);
        } else {
            Ui.sheet(this, R.string.addzone, new int[][] {{R.drawable.ic_zone, R.string.zone, R.string.zoneabout}, {R.drawable.ic_route, R.string.track, R.string.trackabout},
                    {R.drawable.ic_download, R.string.countries, R.string.countriesabout}}, this::choosePlace, this::chooseRoute, this::showCountries);
        }
    }

    private void chooseFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        startActivityForResult(i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), CHOOSE);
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

    /** Brings everything on the screen up to date. The list is only made again when routes came, went or changed places. */
    private void show() {
        final Library library = Library.get(this);
        List<Library.Entry> all = library.all();
        contact.setText(library.lastCall == 0 ? getString(R.string.nocall) : getString(R.string.lastcall,
                DateUtils.formatDateTime(this, library.lastCall, DateUtils.FORMAT_SHOW_TIME)));
        showMaps();
        if (!all.isEmpty() && all.get(0).id > newest) {     // just added, here or in gpx.studio
            newest = open = all.get(0).id;
            turnTo(ROUTES);
            pages[ROUTES].scrollTo(0, 0);
        }
        showBanners(library.pending() || MapShop.get(this).pending(), library.removing());
        StringBuilder now = new StringBuilder().append(library.active());
        for (Library.Entry e : all) {
            now.append(' ').append(e.id).append(e.name);
        }
        if (now.toString().equals(shown)) {
            for (RouteCard c : cards) {
                c.update();
            }
            return;
        }
        shown = now.toString();
        list.removeAllViews();
        cards.clear();
        if (all.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.text(this, getString(R.string.noroutes), 17, R.color.ink, true));
            empty.addView(Ui.text(this, getString(R.string.empty), 15, R.color.quiet, false), Ui.below(this, 6));
            list.addView(empty, Ui.below(this, 14));
        }
        for (Library.Entry e : all) {
            RouteCard c = new RouteCard(this, e, library, actions);
            c.setOpen(e.id == open, false);
            cards.add(c);
            list.addView(c, Ui.below(this, 10));
        }
    }

    private String shownBanners = "";

    private void showBanners(boolean pending, boolean removing) {
        String now = WatchService.portTaken + " " + (reading > 0) + " " + pending + " " + removing;
        if (now.equals(shownBanners)) {
            return;
        }
        shownBanners = now;
        banners.removeAllViews();
        if (WatchService.portTaken) {
            banners.addView(banner(R.drawable.ic_watch, R.string.port), Ui.below(this, 14));
        } else if (removing) {
            banners.addView(banner(R.drawable.ic_watch, R.string.removehelp), Ui.below(this, 14));
        } else if (pending) {
            banners.addView(banner(R.drawable.ic_watch, R.string.help), Ui.below(this, 14));
        }
        if (reading > 0) {
            banners.addView(banner(R.drawable.ic_route, R.string.reading), Ui.below(this, 14));
        }
    }

    private View banner(int image, int words) {
        LinearLayout l = Ui.row(this);
        l.setBackground(Ui.shape(this, R.color.soft, 16));
        l.setPadding(dp(14), dp(12), dp(14), dp(12));
        l.addView(Ui.icon(this, image, R.color.accent));
        TextView t = Ui.text(this, getString(words), 14, R.color.ink, false);
        t.setPadding(dp(12), 0, 0, 0);
        l.addView(t, Ui.share());
        return l;
    }

    private final RouteCard.Actions actions = new RouteCard.Actions() {
        /** Opens one route and closes the one that was open. */
        @Override public void toggle(final RouteCard card) {
            open = card.isOpen() ? 0 : card.route.id;
            TransitionManager.beginDelayedTransition(pages[ROUTES], new AutoTransition().setDuration(180));
            for (RouteCard c : cards) {
                if (c.isOpen() || c == card) {
                    c.setOpen(c.route.id == open, true);
                }
            }
            if (open != 0) {
                handler.postDelayed(() -> reveal(card), 200);
            }
        }

        @Override public void use(Library.Entry e) {
            Library.get(MainActivity.this).activate(e.id);
            changed();
        }

        @Override public void again(Library.Entry e) {
            Library.get(MainActivity.this).setSent(e.id, null);
            changed();
        }

        @Override public void changed() {
            WatchService.start(MainActivity.this);
            show();
        }

        @Override public void zone(Library.Entry e) {
            along(e);
        }

        @Override public void rename(Library.Entry e) {
            askName(e);
        }

        @Override public void remove(final Library.Entry e) {
            Library library = Library.get(MainActivity.this);
            new AlertDialog.Builder(MainActivity.this).setTitle(getString(R.string.removeroute, e.name))
                    .setMessage(library.active() == e.id ? R.string.removeactive : R.string.removeother)
                    .setPositiveButton(R.string.remove, (d, w) -> {
                        library.remove(e.id);
                        if (library.pending()) {
                            WatchService.start(MainActivity.this);      // the watch has to hear of it
                        }
                        show();
                    }).setNegativeButton(R.string.cancel, null).show();
        }
    };

    /** Scrolls so that an opened card starts on the screen and shows as much as possible. */
    private void reveal(View card) {
        ScrollView p = pages[ROUTES];
        int top = list.getTop() + card.getTop() - dp(12), bottom = list.getTop() + card.getBottom() + dp(82);     // above the button to add something
        if (top < p.getScrollY()) {
            p.smoothScrollTo(0, top);
        } else if (bottom > p.getScrollY() + p.getHeight()) {
            p.smoothScrollTo(0, Math.min(top, bottom - p.getHeight()));
        }
    }

    private void askName(final Library.Entry e) {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(24)});     // as much as fits on the watch
        input.setText(e.name);
        input.selectAll();
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(input);
        AlertDialog d = new AlertDialog.Builder(this).setTitle(R.string.renameroute).setView(box).setPositiveButton(R.string.save, (x, w) -> {
            Library.get(this).rename(e.id, input.getText().toString());
            show();
        }).setNegativeButton(R.string.cancel, null).create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        input.requestFocus();
    }

    /** How much room there is on the watch, and the zones. */
    private void showMaps() {
        final MapShop shop = MapShop.get(this);
        if (!shop.installed() && loading < 0) {
            if (!shownMaps.equals("none")) {
                shownMaps = "none";
                maps.removeAllViews();
                LinearLayout card = Ui.card(this);
                card.addView(Ui.text(this, getString(R.string.nomaps), 15, R.color.ink, false));
                maps.addView(card, Ui.below(this, 14));
            }
            return;
        }
        double speed = shop.speed();
        long left = shop.bytesLeft(), used = shop.chosenBytes();
        String more = getString(R.string.used, used / 1e6, MapShop.ROOM / 1e6);
        if (shop.isFull()) {
            more += "\n" + getString(R.string.full);
        } else if (left > 0 && speed > 0) {
            more += "\n" + getString(R.string.speed, speed / 1000, Math.max(1, Math.round(left / speed / 60)));
        } else if (shop.pending()) {
            more += "\n" + getString(R.string.help);
        }
        // the rows are made again only when other ones must be shown, so that a switch never disappears under a finger
        StringBuilder now = new StringBuilder().append(loading >= 0);
        for (MapShop.Area a : shop.all()) {
            now.append(' ').append(a.chosen).append(a.percent >= 0);
        }
        for (MapShop.Zone z : shop.zones()) {
            now.append(' ').append(z.number).append(z.chosen());
        }
        if (!now.toString().equals(shownMaps)) {
            shownMaps = now.toString();
            buildMaps(shop);
        }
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
        ((TextView) maps.findViewWithTag("free")).setText(getString(R.string.room, Math.max(0, MapShop.ROOM - used) / 1e6));
        ((TextView) maps.findViewWithTag("more")).setText(more);
        ((ProgressBar) maps.findViewWithTag("bar")).setProgress((int) (100 * used / MapShop.ROOM));
        if (loading >= 0) {
            ((TextView) maps.findViewWithTag("loading")).setText(getString(R.string.loading, loadingName, loading));
        }
    }

    private void buildMaps(final MapShop shop) {
        maps.removeAllViews();
        LinearLayout room = Ui.card(this);
        TextView free = Ui.text(this, "", 20, R.color.ink, true);
        free.setTag("free");
        room.addView(free);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setTag("bar");
        bar.setMax(100);
        bar.setProgressDrawable(getDrawable(R.drawable.bar));
        LinearLayout.LayoutParams thin = new LinearLayout.LayoutParams(-1, dp(8));
        thin.setMargins(0, dp(10), 0, dp(10));
        room.addView(bar, thin);
        TextView more = Ui.text(this, "", 14, R.color.quiet, false);
        more.setTag("more");
        room.addView(more);
        maps.addView(room, Ui.below(this, 14));
        if (loading >= 0) {
            LinearLayout card = row(getString(R.string.countries), "loading");
            card.addView(Ui.round(this, R.drawable.ic_close, R.string.stop, 0, v -> stop = true), new LinearLayout.LayoutParams(dp(48), dp(48)));
            maps.addView(card, Ui.below(this, 10));
        }
        for (final MapShop.Zone z : shop.zones()) {
            LinearLayout card = row(getString(z.lat.length > 1 ? R.string.trackname : R.string.zonename, z.name, z.km), "zone" + z.number);
            if (z.chosen()) {
                card.addView(Ui.round(this, R.drawable.ic_delete, R.string.remove, 0, v -> {
                    new AlertDialog.Builder(this).setTitle(getString(R.string.removezone, z.name)).setPositiveButton(R.string.remove, (d, w) -> {
                        shop.remove(z);
                        if (shop.pending()) {
                            WatchService.start(this);
                        }
                        show();
                    }).setNegativeButton(R.string.cancel, null).show();
                }), new LinearLayout.LayoutParams(dp(48), dp(48)));
            }
            maps.addView(card, Ui.below(this, 10));
        }
        if (shop.zones().isEmpty() && shop.installed()) {
            LinearLayout card = Ui.card(this);
            card.addView(Ui.text(this, getString(R.string.nozones), 15, R.color.quiet, false));
            maps.addView(card, Ui.below(this, 10));
        }
        for (final MapShop.Area a : shop.all()) {
            if (!a.chosen && a.percent < 0) {
                continue;                   // whole departments can't be added any more, but those from before can go
            }
            LinearLayout card = row(a.name + " (" + a.code + ")", a.code);
            Switch on = new Switch(this);
            on.setChecked(a.chosen);
            on.setContentDescription(a.name);
            on.setOnCheckedChangeListener((v, checked) -> {
                if (!shop.choose(a, checked)) {
                    Toast.makeText(this, R.string.noroom, Toast.LENGTH_LONG).show();
                } else if (shop.pending()) {
                    WatchService.start(this);
                }
                shownMaps = "";
                show();
            });
            card.addView(on);
            maps.addView(card, Ui.below(this, 10));
        }
    }

    /** A card with a title, and a line below it that is filled in later. */
    private LinearLayout row(String title, String tag) {
        LinearLayout card = Ui.row(this);
        card.setBackground(Ui.shape(this, R.color.card, 20));
        card.setPadding(dp(16), dp(12), dp(8), dp(12));
        LinearLayout words = Ui.column(this);
        words.addView(Ui.text(this, title, 16, R.color.ink, true));
        TextView state = Ui.text(this, "", 14, R.color.quiet, false);
        state.setTag(tag);
        words.addView(state);
        card.addView(words, Ui.share());
        return card;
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
        box.addView(Ui.button(this, R.drawable.ic_here, R.string.here, false, v -> locate(true)), Ui.below(this, 10));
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
                    TextView t = Ui.text(MainActivity.this, p.department == null ? p.name : p.name + " (" + p.department + ")", 17, R.color.ink, false);
                    t.setPadding(dp(4), dp(11), dp(4), dp(11));
                    t.setBackground(Ui.touchable(MainActivity.this, 0, 10));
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

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
