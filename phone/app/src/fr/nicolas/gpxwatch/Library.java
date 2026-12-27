package fr.nicolas.gpxwatch;

import android.content.Context;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The routes kept on the phone, the newest first; one of them is on the watch. Used from the screen and from the server thread. */
final class Library {
    private static final int PART = 6000;       // bytes per answer; the watch takes about 16 KB of text at most

    static final String MAIN = "carte";         // the map app on the watch that takes maps from the phone
    static final String[] SLOPE = {"pente", "montee"};      // the apps there that show the slope: the whole route, and the climb
    private static final int SHORT = 6;         // bytes per point for the map: it needs no heights

    static final class Entry {
        int id, climbs, turns, length, up, progress;
        String name;
        boolean map = true, slope = true;       // which screens on the watch it is for
        final java.util.Set<String> sentTo = new java.util.TreeSet<String>();     // the apps on the watch that have it
        byte[] points;
        byte[] forks;                           // see Forks.java
        JSONObject about;                       // what the watch needs, without the points

        boolean isFor(String app) {
            return slope(app) ? slope : map;
        }

        /** What an app on the watch gets: the older ones 10 bytes per point; the map 6 of them, and then the forks. */
        byte[] body(boolean forMap) {
            if (!forMap) {
                return points;
            }
            int n = points.length / Route.POINT;
            byte[] b = new byte[n * SHORT + forks.length];
            for (int i = 0; i < n; i++) {
                System.arraycopy(points, i * Route.POINT, b, i * SHORT, SHORT);
            }
            System.arraycopy(forks, 0, b, n * SHORT, forks.length);
            return b;
        }

        /** Latitudes and longitudes along the route, at least so many metres apart. */
        double[][] places(int metres) throws JSONException {
            int n = points.length / Route.POINT, scale = about.getInt("s"), unit = about.getInt("u"), last = -metres, k = 0;
            double[] lat = new double[n], lon = new double[n];
            for (int i = 0; i < n; i++) {
                int at = value(i, 4) * unit;
                if (at - last >= metres || i == n - 1) {
                    lat[k] = MapShop.lat(about.getInt("y0") + (double) scale * value(i, 2));
                    lon[k++] = MapShop.lon(about.getInt("x0") + (double) scale * value(i, 0));
                    last = at;
                }
            }
            return new double[][] {java.util.Arrays.copyOf(lat, k), java.util.Arrays.copyOf(lon, k)};
        }

        private int value(int i, int at) {
            return points[i * Route.POINT + at] & 255 | (points[i * Route.POINT + at + 1] & 255) << 8;
        }

        JSONObject about(boolean forMap) throws JSONException {
            JSONObject o = new JSONObject(about.toString()).put("parts", (body(forMap).length + PART - 1) / PART);
            if (forMap) {
                o.remove("climbs");
                if (forks.length > 0) {
                    o.remove("turns");
                }
                o.put("w", SHORT).put("n", points.length / Route.POINT);
            }
            return o;
        }
    }

    private static boolean slope(String app) {
        return java.util.Arrays.asList(SLOPE).contains(app);
    }

    private static Library instance;
    private final File folder;
    private final List<Entry> entries = new ArrayList<Entry>();
    private final java.util.Set<String> apps = new java.util.TreeSet<String>();     // MAIN and SLOPE once they have called
    private static final int SOON = 40000;      // ms; a call so soon after the last one means that no run is going on (the watch then asks only once a minute)
    private final java.util.Map<String, Integer> held = new java.util.TreeMap<String, Integer>();    // the route that each app on the watch keeps, also one that is deleted here
    private final java.util.Map<String, Long> told = new java.util.HashMap<String, Long>();          // when an app was told to delete its route
    private int active;                         // the route for the watch, or 0
    long lastCall;                              // when the watch last asked for something

    static synchronized Library get(Context c) {
        if (instance == null) {
            instance = new Library(new File(c.getFilesDir(), "routes"));
        }
        return instance;
    }

    Library(File folder) {
        this.folder = folder;
        folder.mkdirs();
        File[] files = folder.listFiles();
        for (File f : files == null ? new File[0] : files) {
            try {
                entries.add(entry(new JSONObject(new String(bytes(new FileInputStream(f)), "UTF-8"))));
            } catch (Exception e) {
                f.delete();                     // damaged, for example when the phone was switched off while saving
            }
        }
        try {
            for (String s : new String(bytes(new FileInputStream(appsFile())), "UTF-8").split("\n")) {
                if (s.equals(MAIN) || slope(s)) {
                    apps.add(s);
                }
            }
        } catch (IOException e) {
            // none has called yet
        }
        try {
            active = Integer.parseInt(new String(bytes(new FileInputStream(activeFile())), "UTF-8").trim());
        } catch (IOException e) {
            // none was chosen yet
        } catch (NumberFormatException e) {
            android.util.Log.w("gpxwatch", e);
        }
        java.util.Collections.sort(entries, new java.util.Comparator<Entry>() {
            @Override public int compare(Entry a, Entry b) { return Integer.compare(b.id, a.id); }
        });
        if (active == 0 && !entries.isEmpty() && !activeFile().exists()) {
            active = entries.get(0).id;         // saved by an older version, which sent them all
        }
        try {
            for (String s : new String(bytes(new FileInputStream(heldFile())), "UTF-8").split("\n")) {
                if (s.matches("[a-z0-9-]{1,20} [0-9]{1,10}")) {
                    held.put(s.split(" ")[0], (int) Long.parseLong(s.split(" ")[1]));
                }
            }
        } catch (IOException e) {
            for (Entry k : entries) {           // an older version only noted it with the routes
                for (String app : k.sentTo) {
                    held.put(app, k.id);
                }
            }
        }
    }

    private File appsFile() {
        return new File(folder.getAbsoluteFile().getParentFile(), "watchapps.txt");
    }

    private File activeFile() {
        return new File(folder.getAbsoluteFile().getParentFile(), "active.txt");
    }

    private File heldFile() {
        return new File(folder.getAbsoluteFile().getParentFile(), "watchhas.txt");
    }

    /** Notes which route an app on the watch keeps, or null for none. */
    private void hold(String app, Integer id) {
        told.remove(app);
        if (id == null ? held.remove(app) == null : id.equals(held.put(app, id))) {
            return;
        }
        StringBuilder text = new StringBuilder();
        for (java.util.Map.Entry<String, Integer> e : held.entrySet()) {
            text.append(e.getKey()).append(' ').append(e.getValue()).append('\n');
        }
        try {
            FileOutputStream f = new FileOutputStream(heldFile());
            try {
                f.write(text.toString().getBytes("UTF-8"));
            } finally {
                f.close();
            }
        } catch (IOException e) {
            android.util.Log.w("gpxwatch", e);  // it is known until the app is closed
        }
    }

    /** True when an app on the watch keeps a route that is not meant for it any more. */
    private boolean leftover(String app) {
        Integer id = held.get(app);
        Entry e = find(active);
        return id != null && (e == null || e.id != id || !e.isFor(app));
    }

    /** True while the watch still has to delete a route, and no other one takes its place. */
    synchronized boolean removing() {
        for (String app : held.keySet()) {
            if (leftover(app) && waiting(app) == null) {
                return true;
            }
        }
        return false;
    }

    /** The same for one route and the apps of a kind. */
    synchronized boolean removing(Entry e, boolean map) {
        for (String app : held.keySet()) {
            if (slope(app) != map && held.get(app) == e.id && leftover(app)) {
                return true;
            }
        }
        return false;
    }

    /** The route for the watch, or 0. */
    synchronized int active() {
        return active;
    }

    /** Puts another route on the watch in place of the one there, or none for 0. */
    synchronized void activate(int id) {
        Entry before = find(active), e = find(id);
        if (before != null && before != e) {
            before.sentTo.clear();              // the watch deletes it
            before.progress = 0;
            keep(before);
        }
        active = e == null ? 0 : id;
        try {
            FileOutputStream f = new FileOutputStream(activeFile());
            try {
                f.write(("" + active).getBytes("UTF-8"));
            } finally {
                f.close();
            }
        } catch (IOException x) {
            android.util.Log.w("gpxwatch", x);  // it stays chosen until the app is closed
        }
    }

    private void remember(String app) {
        if ((app.equals(MAIN) || slope(app)) && apps.add(app)) {
            try {
                FileOutputStream f = new FileOutputStream(appsFile());
                try {
                    f.write(String.join("\n", apps).getBytes("UTF-8"));
                } finally {
                    f.close();
                }
            } catch (IOException e) {
                android.util.Log.w("gpxwatch", e);  // it is remembered at the next start
            }
        }
    }

    synchronized List<Entry> all() {
        return new ArrayList<Entry>(entries);
    }

    synchronized Entry add(Route r) throws IOException {
        try {
            int id = (int) (System.currentTimeMillis() / 1000);
            while (find(id) != null) {
                id++;
            }
            JSONObject o = new JSONObject().put("id", id).put("name", r.name).put("x0", r.x0).put("y0", r.y0).put("s", r.scale).put("u", r.unit)
                    .put("length", r.length).put("up", r.up).put("climbs", list(r.climbs)).put("turns", list(r.turns)).put("forks", Base64.encodeToString(r.forks, Base64.NO_WRAP))
                    .put("points", Base64.encodeToString(r.points, Base64.NO_WRAP));
            Entry e = entry(o);
            save(e);
            entries.add(0, e);
            activate(id);
            return e;
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    /** Gives a route another name. The watch gets it when the route is sent the next time. */
    synchronized void rename(int id, String name) {
        Entry e = find(id);
        name = Route.shortName(name);
        if (e != null && !name.isEmpty()) {
            try {
                e.about.put("name", name);
            } catch (JSONException x) {
                throw new IllegalStateException(x);     // only for a missing key
            }
            e.name = name;
            keep(e);
        }
    }

    synchronized void remove(int id) {
        Entry e = find(id);
        if (e != null) {
            if (active == id) {
                activate(0);
            }
            entries.remove(e);
            new File(folder, id + ".json").delete();
        }
    }

    /** Notes that an app on the watch has the route, or with null that it must be sent to all of them again. */
    synchronized void setSent(int id, String app) {
        Entry e = find(id);
        if (e != null) {
            if (app == null) {
                e.sentTo.clear();
            } else {
                e.sentTo.add(app);
            }
            e.progress = 0;
            keep(e);
        }
    }

    /** Chooses the screens that a route is for. */
    synchronized void setFor(int id, boolean map, boolean slope) {
        Entry e = find(id);
        if (e != null) {
            e.map = map;
            e.slope = slope;
            for (String app : apps) {
                if (!e.isFor(app)) {
                    e.sentTo.remove(app);       // it deletes the route at its next call
                }
            }
            keep(e);
        }
    }

    private void keep(Entry e) {
        try {
            save(e);
        } catch (IOException x) {
            android.util.Log.w("gpxwatch", x);  // at worst it is sent once more
        }
    }

    /** True when the map, or one of the slope apps, has called before. */
    synchronized boolean knows(boolean map) {
        for (String app : apps) {
            if (slope(app) != map) {
                return true;
            }
        }
        return false;
    }

    /** True when all apps of a kind that have called before have the route. */
    synchronized boolean there(Entry e, boolean map) {
        for (String app : apps) {
            if (slope(app) != map && !e.sentTo.contains(app)) {
                return false;
            }
        }
        return knows(map);
    }

    /** True while an app on the watch lacks a route that is for it, or has one to delete. Before the first call, any new route counts. */
    synchronized boolean pending() {
        if (removing()) {
            return true;
        }
        for (String app : apps) {
            if (waiting(app) != null) {
                return true;
            }
        }
        return apps.isEmpty() && active != 0;
    }

    /** The route that this app doesn't have yet, or null. */
    private Entry waiting(String app) {
        Entry e = find(active);
        return e != null && e.isFor(app) && !e.sentTo.contains(app) ? e : null;
    }

    /** Answers a request of the watch, or returns null when it makes no sense. Recent versions of the apps on the watch
     *  understand forks and delete the routes that they are not told to keep. */
    synchronized String answer(String path, int id, int part, int half, String report, String caller, boolean recent, MapShop shop) {
        try {
            lastCall = System.currentTimeMillis();
            String app = caller == null || !caller.matches("[a-z0-9-]{1,20}") ? MAIN : caller;    // older versions don't say who they are
            boolean forMap = recent && !slope(app);
            if (path.equals("/route")) {
                remember(app);
                Entry e = waiting(app);
                boolean main = app.equals(MAIN);    // maps would take their time and room twice
                if (main && report != null) {
                    shop.report(report);
                }
                if (e != null) {
                    return e.about(forMap).toString();
                }
                JSONObject o = new JSONObject().put("id", 0);
                if (recent) {
                    JSONArray ids = new JSONArray();
                    Entry k = find(active);
                    if (k != null && k.isFor(app)) {
                        ids.put(k.id);
                    }
                    o.put("routes", ids);
                    if (leftover(app)) {
                        // the watch deletes it now, except during a run; so only a second call soon after shows that it is gone
                        Long before = told.get(app);
                        if (before != null && lastCall - before < SOON) {
                            hold(app, null);
                        } else {
                            told.put(app, lastCall);
                        }
                    }
                } else {
                    hold(app, null);            // these versions never delete a route
                }
                return (main ? o.put("maps", shop.wanted()) : o).toString();
            }
            if (path.equals("/map")) {
                JSONObject o = shop.describe(id);
                return o == null ? null : o.toString();
            }
            if (path.equals("/block")) {
                String text = shop.block(id, part, half);
                return text == null ? null : new JSONObject().put("points", text).put("news", waiting(MAIN) != null || shop.hasNews()).toString().replace("\\/", "/");
            }
            if (path.equals("/done")) {
                hold(app, id);                  // also when the route was deleted here while it was on its way
            }
            Entry e = find(id);
            if (e == null) {
                return null;
            }
            byte[] body = e.body(forMap);
            int parts = (body.length + PART - 1) / PART;
            if (path.equals("/part") && part >= 0 && part < parts) {
                e.progress = 100 * (part + 1) / parts;
                int from = part * PART;
                String text = Base64.encodeToString(body, from, Math.min(PART, body.length - from), Base64.NO_WRAP);
                return new JSONObject().put("points", text).toString().replace("\\/", "/");
            }
            if (path.equals("/done")) {
                setSent(id, app);
                return new JSONObject().put("more", waiting(app) != null).toString();
            }
            return null;
        } catch (IOException e) {
            android.util.Log.w("gpxwatch", e);
            return null;
        } catch (JSONException e) {
            android.util.Log.w("gpxwatch", e);
            return null;
        }
    }

    private Entry find(int id) {
        for (Entry e : entries) {
            if (e.id == id) {
                return e;
            }
        }
        return null;
    }

    private void save(Entry e) throws IOException {
        try {
            JSONObject o = new JSONObject(e.about.toString()).put("sentTo", new JSONArray(e.sentTo)).put("map", e.map).put("slope", e.slope)
                    .put("points", Base64.encodeToString(e.points, Base64.NO_WRAP)).put("forks", Base64.encodeToString(e.forks, Base64.NO_WRAP));
            FileOutputStream f = new FileOutputStream(new File(folder, e.id + ".json"));
            try {
                f.write(o.toString().getBytes("UTF-8"));
            } finally {
                f.close();
            }
        } catch (JSONException x) {
            throw new IOException(x);
        }
    }

    private static Entry entry(JSONObject o) throws JSONException {
        Entry e = new Entry();
        e.id = o.getInt("id");
        e.name = o.getString("name");
        e.length = o.getInt("length");
        e.up = o.getInt("up");
        e.climbs = o.getJSONArray("climbs").length() / 5;
        e.turns = o.getJSONArray("turns").length() / 2;
        e.map = o.optBoolean("map", true);
        e.slope = o.optBoolean("slope", true);
        JSONArray to = o.optJSONArray("sentTo");
        for (int i = 0; to != null && i < to.length(); i++) {
            e.sentTo.add(to.getString(i));
        }
        o.remove("sentTo");
        e.forks = Base64.decode(o.optString("forks", ""), Base64.DEFAULT);
        o.remove("forks");
        o.remove("map");
        o.remove("slope");
        e.points = Base64.decode(o.getString("points"), Base64.DEFAULT);
        o.remove("points");
        o.remove("sent");
        e.about = o;
        return e;
    }

    private static JSONArray list(int[] v) {
        JSONArray a = new JSONArray();
        for (int i : v) {
            a.put(i);
        }
        return a;
    }

    static byte[] bytes(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n = in.read(b); n > 0; n = in.read(b)) {
                o.write(b, 0, n);
            }
            return o.toByteArray();
        } finally {
            in.close();
        }
    }
}
