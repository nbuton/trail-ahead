package fr.nicolas.gpxwatch;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The maps on this phone, by department or by piece of a country, and the zones cut out of them, which of them belong on the watch, and how far the
 *  watch has got. */
final class MapShop {
    /** The watch gives an app about 10 MB; routes and settings need a little of it. */
    static final long ROOM = 9600000;
    /** In this app: the codes of the departments that go into the watch by cable, written by tools/build.sh. */
    static final String BUILT_IN = "builtin.txt";
    static final String STEPS = "steps.json";       // the codes of the packed maps, in this app
    private static final int NUMBER = 100000;       // more than any id in list.json
    private static final int WORLD = 1 << 25;       // width of the world in map units, see tools/pack.py of the watch app

    /** Where the maps come from: folders with the countries that were downloaded. */
    interface Files {
        InputStream open(String name) throws IOException;
        /** The lists of the maps that there are, one for each country; see tools/countries.py of the watch app. */
        List<InputStream> lists();
    }

    static final class Area {
        int id, version;
        int percent = -1;           // on the watch; -1 when it isn't there
        long bytes;
        String code, name;
        double west, north, east, south;
        String country;             // two letters
        String border;              // for a strip along the French border, the country that it is part of
        boolean chosen;
        boolean cable;              // also one of the maps that go into the watch by cable
        Area whole;                 // for a part of a zone: the department that it is cut from
        boolean missing;            // the maps that it is cut from are not on this phone now
        int[] blocks;               // and the numbers of the blocks that it takes from there
    }

    /** Everything within a distance of a point or of a route, in full detail. For the watch it is one small map per department. */
    static final class Zone {
        int number, km;
        String name;
        double[] lat, lon;          // one point, or the points of a route
        private boolean moved;      // cut from other maps than before
        boolean builtIn;            // some of it is in the watch already, by cable, and left out here
        final List<Area> parts = new ArrayList<Area>();

        long bytes() {
            long n = 0;
            for (Area a : parts) {
                n += a.bytes;
            }
            return n;
        }

        boolean chosen() {
            return parts.get(0).chosen;
        }

        /** True when it can't be sent now, because its maps are not on this phone. */
        boolean missing() {
            for (Area a : parts) {
                if (a.missing) {
                    return true;
                }
            }
            return false;
        }

        /** On the watch; -1 when nothing is there. */
        int percent() {
            double n = 0;
            boolean any = false;
            for (Area a : parts) {
                any |= a.percent >= 0;
                n += (double) Math.max(0, a.percent) * a.bytes;
            }
            return any ? (int) (n / bytes()) : -1;
        }
    }

    private static MapShop instance;
    private final Files files;
    private final SharedPreferences store;
    private final List<Area> areas = new ArrayList<Area>();
    private final List<Zone> zones = new ArrayList<Zone>();
    private final List<String> cable = new ArrayList<String>();     // their codes
    private final List<String> telling = new ArrayList<String>();   // what the watch has told so far
    private String known;           // the maps found last time; null before the first
    private final java.util.Map<String, java.lang.ref.SoftReference<MapData>> data = new java.util.HashMap<String, java.lang.ref.SoftReference<MapData>>();   // by code
    private Area open;              // the area whose header is in memory
    private JSONObject header;
    private long[] starts;
    private boolean changed;        // the choice changed since the watch last asked
    private boolean full;
    private final long[] times = new long[20];
    private final int[] sizes = new int[20];
    private int calls;

    static synchronized MapShop get(final Context c) {
        if (instance == null) {
            final Context app = c.getApplicationContext();
            instance = new MapShop(new Files() {
                @Override public InputStream open(String name) throws IOException {
                    if (name.equals(STEPS) || name.equals(BUILT_IN)) {
                        return app.getAssets().open(name);
                    }
                    for (File country : Countries.folders(app)) {
                        InputStream in = Countries.file(country, name);
                        if (in != null) {
                            return in;
                        }
                    }
                    throw new java.io.FileNotFoundException(name);
                }

                @Override public List<InputStream> lists() {
                    List<InputStream> l = new ArrayList<InputStream>();
                    for (File country : Countries.folders(app)) {
                        try {
                            l.add(Countries.file(country, "list.json"));
                        } catch (IOException e) {
                            android.util.Log.w("gpxwatch", e);
                        }
                    }
                    return l;
                }
            }, app.getSharedPreferences("maps", Context.MODE_PRIVATE));
        }
        return instance;
    }

    MapShop(Files files, SharedPreferences store) {
        this.files = files;
        this.store = store;
        if (told()) {
            for (String s : fixed()) {
                cable.add(s.split("\\|")[0]);
            }
        } else {
            try {
                cable.addAll(java.util.Arrays.asList(new String(Library.bytes(files.open(BUILT_IN)), "UTF-8").trim().split("\\s+")));
            } catch (IOException e) {
                android.util.Log.w("gpxwatch", e);      // then none are left out of the zones
            }
        }
        reload();
    }

    /** True once the watch has told which maps it has by cable; the map app there does so since 0.7.5. */
    synchronized boolean told() {
        return store.getString("fixed", null) != null;
    }

    /** The maps that the watch has by cable, as "code|name". */
    private List<String> fixed() {
        String s = store.getString("fixed", "");
        return s.isEmpty() ? new ArrayList<String>() : java.util.Arrays.asList(s.split("\n"));
    }

    /** Their names. Until the watch has told, those that this app was built with. */
    synchronized List<String> builtIn() {
        List<String> names = new ArrayList<String>();
        if (told()) {
            for (String s : fixed()) {
                names.add(s.substring(s.indexOf('|') + 1));
            }
        } else {
            for (Area a : areas) {
                if (a.cable) {
                    names.add(a.code + " " + a.name);
                }
            }
        }
        return names;
    }

    /** The watch tells which maps it has by cable: some of the names, from number `from` of `all`. Returns null when an earlier part is lacking. */
    synchronized String fixed(int from, int all, String names) {
        if (from == 0) {
            telling.clear();
        }
        if (from != telling.size() || all < 0 || all > 1000 || names == null) {
            return null;
        }
        for (String s : names.split("~")) {
            if (s.indexOf('|') > 0 && s.indexOf('\n') < 0) {
                telling.add(s);
            }
        }
        if (telling.size() >= all) {
            store.edit().putString("fixed", String.join("\n", telling)).apply();
            cable.clear();
            for (String s : telling) {
                cable.add(s.split("\\|")[0]);
            }
            for (Area a : areas) {
                a.cable = cable.contains(a.code);
            }
            telling.clear();
        }
        return "{\"ok\":true}";
    }

    /** Looks for the maps again; some may have been downloaded or deleted since the last time. */
    synchronized void reload() {
        List<Area> found = new ArrayList<Area>();
        java.util.Set<String> codes = new java.util.HashSet<String>();
        StringBuilder now = new StringBuilder();
        try {
            for (InputStream in : files.lists()) {
                JSONArray list = new JSONArray(new String(Library.bytes(in), "UTF-8"));
                for (int i = 0; i < list.length(); i++) {
                    JSONObject o = list.getJSONObject(i);
                    Area a = new Area();
                    a.id = o.getInt("id");
                    a.version = o.getInt("version");
                    a.bytes = o.getLong("bytes");
                    a.code = o.getString("code");
                    a.name = o.getString("name");
                    a.border = o.optString("border", null);
                    a.country = o.optString("country", "FR");
                    a.west = o.getDouble("west");
                    a.north = o.getDouble("north");
                    a.east = o.getDouble("east");
                    a.south = o.getDouble("south");
                    a.chosen = store.getBoolean("chosen" + a.id, false);
                    a.percent = store.getInt("percent" + a.id, -1);
                    a.cable = cable.contains(a.code);
                    now.append(a.code).append(a.version).append(' ');
                    codes.add(a.country);
                    found.add(a);
                }
            }
            if (now.toString().equals(known)) {
                return;
            }
            known = now.toString();
            for (int i = found.size() - 1; i >= 0; i--) {
                if (found.get(i).border != null && codes.contains(found.get(i).border)) {
                    found.remove(i);            // the strip along the border is part of a country that is here now
                }
            }
            areas.clear();
            zones.clear();
            synchronized (data) {
                data.clear();
            }
            open = null;
            areas.addAll(found);
            JSONArray l = new JSONArray(store.getString("zones", "[]"));
            boolean other = false;
            for (int i = 0; i < l.length(); i++) {
                Zone z = zone(l.getJSONObject(i), codes);
                if (z != null) {
                    zones.add(z);
                    other |= z.moved;
                }
            }
            if (other) {
                changed = true;
                saveZones();
            }
        } catch (IOException e) {
            android.util.Log.w("gpxwatch", e);
        } catch (JSONException e) {
            android.util.Log.w("gpxwatch", e);
        }
    }

    /** Changes when other maps are found. */
    synchronized int version() {
        return known.hashCode();
    }

    synchronized boolean installed() {
        return !areas.isEmpty();
    }

    /** The maps that touch a rectangle. */
    synchronized List<Area> at(double south, double west, double north, double east) {
        List<Area> l = new ArrayList<Area>();
        for (Area a : areas) {
            if (a.south < north && a.north > south && a.west < east && a.east > west) {
                l.add(a);
            }
        }
        return l;
    }

    /** One of the files that the maps are made of. */
    InputStream file(String name) throws IOException {
        return files.open(name);
    }

    synchronized List<Zone> zones() {
        return new ArrayList<Zone>(zones);
    }

    /** Departments and parts of zones: everything that the watch sees as a map. */
    private List<Area> every() {
        List<Area> l = new ArrayList<Area>(areas);
        for (Zone z : zones) {
            l.addAll(z.parts);
        }
        return l;
    }

    /** Works out a zone without adding it. It has no parts when the point is outside the maps. */
    synchronized Zone measure(String name, double[] lat, double[] lon, int km) throws IOException, JSONException {
        Zone z = new Zone();
        z.name = name;
        z.lat = lat;
        z.lon = lon;
        z.km = km;
        double s = 90, n = -90, w = 180, e = -180;
        for (int i = 0; i < lat.length; i++) {
            s = Math.min(s, lat[i]);
            n = Math.max(n, lat[i]);
            w = Math.min(w, lon[i]);
            e = Math.max(e, lon[i]);
        }
        double north = km / 111.0, east = north / Math.cos(Math.toRadians(Math.max(Math.abs(s), Math.abs(n))));
        for (Area a : areas) {
            if (a.south < n + north && a.north > s - north && a.west < e + east && a.east > w - east) {
                Area p = part(a, lat, lon, km);
                if (p != null && a.cable) {
                    z.builtIn = true;
                } else if (p != null) {
                    z.parts.add(p);
                }
            }
        }
        return z;
    }

    /** Returns false when there is no room for it. */
    synchronized boolean add(Zone z) {
        if (chosenBytes() > 0 && chosenBytes() + z.bytes() > ROOM) {
            return false;
        }
        z.number = store.getInt("zoneNumber", 0) + 1;
        store.edit().putInt("zoneNumber", z.number).apply();
        for (Area a : z.parts) {
            a.id = NUMBER * z.number + a.whole.id;      // new for every zone: the watch knows a map by its number
            a.name = z.name;
            a.chosen = true;
        }
        zones.add(z);
        changed = true;
        full = false;
        saveZones();
        return true;
    }

    /** The zone disappears from the list once the watch has deleted it. */
    synchronized void remove(Zone z) {
        for (Area a : z.parts) {
            a.chosen = false;
        }
        changed = true;
        full = false;
        forgetZones();
        saveZones();
    }

    private void forgetZones() {
        for (int i = zones.size() - 1; i >= 0; i--) {
            if (!zones.get(i).chosen() && zones.get(i).percent() < 0) {
                zones.remove(i);
            }
        }
    }

    /** The blocks of a department that have a cell within the distance, or null when there are none. */
    private Area part(Area a, double[] lat, double[] lon, int km) throws IOException, JSONException {
        load(a);
        double[] x = new double[lat.length], y = new double[lat.length], r = new double[lat.length];
        for (int i = 0; i < x.length; i++) {
            x[i] = x(lon[i]);
            y[i] = y(lat[i]);
            r[i] = km * 1000.0 / (40075017.0 / WORLD * Math.cos(Math.toRadians(lat[i])));
        }
        List<Integer> blocks = new ArrayList<Integer>();
        JSONArray levels = header.getJSONArray("levels");
        long bytes = 0;
        int base = 0;
        DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(files.open(a.code + ".map"), 4096));
        try {
            long at = 0;
            for (int l = 0; l < levels.length(); l++) {
                JSONObject level = levels.getJSONObject(l);
                JSONArray first = level.getJSONArray("first");
                int cell = 1 << level.getInt("cell"), ox = level.getInt("ox"), oy = level.getInt("oy"), before = blocks.size();
                java.util.TreeSet<Integer> keys = new java.util.TreeSet<Integer>();
                for (int p = 0; p < x.length; p++) {
                    for (int i = (int) ((x[p] - r[p]) / cell); i <= (x[p] + r[p]) / cell; i++) {
                        for (int j = (int) ((y[p] - r[p]) / cell); j <= (y[p] + r[p]) / cell; j++) {
                            double dx = Math.max(0, Math.max(i * (double) cell - x[p], x[p] - (i + 1.0) * cell));
                            double dy = Math.max(0, Math.max(j * (double) cell - y[p], y[p] - (j + 1.0) * cell));
                            if (dx * dx + dy * dy <= r[p] * r[p] && i >= ox && j >= oy && i - ox < 32768 && j - oy < 32768) {
                                keys.add(spread(i - ox) | spread(j - oy) << 1);
                            }
                        }
                    }
                }
                for (int n = 0; n < first.length() && !keys.isEmpty(); n++) {
                    Integer near = keys.ceiling(first.getInt(n));
                    if (near == null || n + 1 < first.length() && near >= first.getInt(n + 1)) {
                        continue;
                    }
                    skip(in, starts[base + n] - at);        // does one of the cells in the block really lie in the zone?
                    int cells = in.readUnsignedByte() | in.readUnsignedByte() << 8;
                    byte[] table = new byte[6 * cells];
                    in.readFully(table);
                    at = starts[base + n] + 2 + table.length;
                    for (int c = 0; c < table.length; c += 6) {
                        if (keys.contains(table[c] & 255 | (table[c + 1] & 255) << 8 | (table[c + 2] & 255) << 16 | (table[c + 3] & 255) << 24)) {
                            blocks.add(base + n);
                            break;
                        }
                    }
                }
                if (blocks.size() == before) {
                    if (l == 0) {
                        return null;
                    }
                    blocks.add(base);                       // the watch wants something in every level
                }
                base += first.length();
            }
        } finally {
            in.close();
        }
        Area p = new Area();
        p.whole = a;
        p.version = a.version;
        p.code = a.code;
        p.blocks = new int[blocks.size()];
        for (int i = 0; i < p.blocks.length; i++) {
            p.blocks[i] = blocks.get(i);
            bytes += starts[p.blocks[i] + 1] - starts[p.blocks[i]];
        }
        p.bytes = bytes;
        return p;
    }

    static double x(double lon) {
        return (lon / 360 + 0.5) * WORLD;
    }

    static double y(double lat) {
        double s = Math.sin(Math.toRadians(lat));
        return (0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * WORLD;
    }

    static double lon(double x) {
        return (x / WORLD - 0.5) * 360;
    }

    static double lat(double y) {
        return Math.toDegrees(2 * Math.atan(Math.exp((0.5 - y / WORLD) * 2 * Math.PI)) - Math.PI / 2);
    }

    /** The ways within a distance of a route, and the junctions there; all in map units. */
    synchronized Ways ways(double[] x, double[] y, double units, List<MapData> data, List<double[]> junctions) throws IOException {
        Ways ways = new Ways();
        java.util.TreeMap<Integer, java.util.TreeSet<Integer>> near = new java.util.TreeMap<Integer, java.util.TreeSet<Integer>>();   // cells by column
        double left = 1e12, top = 1e12, right = 0, bottom = 0;
        for (int i = 0; i < x.length; i++) {
            int steps = i == 0 ? 1 : 1 + (int) (Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]) / units);
            for (int k = 1; k <= steps; k++) {
                double px = i == 0 ? x[0] : x[i - 1] + (x[i] - x[i - 1]) * k / steps, py = i == 0 ? y[0] : y[i - 1] + (y[i] - y[i - 1]) * k / steps;
                for (int cx = (int) (px - units) >> Ways.CELL; cx <= (int) (px + units) >> Ways.CELL; cx++) {
                    java.util.TreeSet<Integer> column = near.get(cx);
                    if (column == null) {
                        near.put(cx, column = new java.util.TreeSet<Integer>());
                    }
                    for (int cy = (int) (py - units) >> Ways.CELL; cy <= (int) (py + units) >> Ways.CELL; cy++) {
                        column.add(cy);
                    }
                }
                left = Math.min(left, px);
                right = Math.max(right, px);
                top = Math.min(top, py);
                bottom = Math.max(bottom, py);
            }
        }
        if (areas.isEmpty()) {
            return ways;
        }
        Ways.prepare(files.open(STEPS));
        for (Area a : areas) {
            if (x(a.west) > right || x(a.east) < left || y(a.north) > bottom || y(a.south) < top) {
                continue;
            }
            try {
                load(a);
                JSONObject level = header.getJSONArray("levels").getJSONObject(0);
                JSONArray list = level.getJSONArray("first");
                int[] first = new int[list.length()];
                for (int i = 0; i < first.length; i++) {
                    first[i] = list.getInt(i);
                }
                int ox = level.getInt("ox"), oy = level.getInt("oy");
                java.util.TreeMap<Integer, List<int[]>> blocks = new java.util.TreeMap<Integer, List<int[]>>();     // the cells to read from each: key, x, y
                for (java.util.Map.Entry<Integer, java.util.TreeSet<Integer>> column : near.entrySet()) {
                    for (int cy : column.getValue()) {
                        int i = column.getKey() - ox, j = cy - oy;
                        if (i < 0 || j < 0 || i > 32767 || j > 32767) {
                            continue;
                        }
                        int key = spread(i) | spread(j) << 1, at = java.util.Arrays.binarySearch(first, key);
                        at = at < 0 ? -at - 2 : at;
                        if (at >= 0) {
                            if (!blocks.containsKey(at)) {
                                blocks.put(at, new ArrayList<int[]>());
                            }
                            blocks.get(at).add(new int[] {key, column.getKey(), cy});
                        }
                    }
                }
                DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(files.open(a.code + ".map"), 16384));
                try {
                    long at = 0;
                    for (java.util.Map.Entry<Integer, List<int[]>> e : blocks.entrySet()) {
                        skip(in, starts[e.getKey()] - at);
                        byte[] b = new byte[(int) (starts[e.getKey() + 1] - starts[e.getKey()])];
                        in.readFully(b);
                        at = starts[e.getKey() + 1];
                        int cells = b[0] & 255 | (b[1] & 255) << 8;
                        for (int[] want : e.getValue()) {
                            for (int c = 0, t = 2; c < cells; c++, t += 6) {
                                if (want[0] == (b[t] & 255 | (b[t + 1] & 255) << 8 | (b[t + 2] & 255) << 16 | (b[t + 3] & 255) << 24)) {
                                    ways.read(want[1], want[2], b, (b[t + 4] & 255 | (b[t + 5] & 255) << 8) + 2);
                                }
                            }
                        }
                    }
                } finally {
                    in.close();
                }
            } catch (JSONException e) {
                throw new IOException(e);
            }
        }
        for (MapData m : data) {
            for (int i = 0; i < m.lat.length; i++) {
                double jx = x(m.lon[i]), jy = y(m.lat[i]);
                java.util.TreeSet<Integer> column = near.get((int) jx >> Ways.CELL);
                if (column != null && column.contains((int) jy >> Ways.CELL)) {
                    junctions.add(new double[] {jx, jy});
                }
            }
        }
        return ways;
    }

    static int spread(int v) {
        v = (v | (v << 8)) & 0x00FF00FF;
        v = (v | (v << 4)) & 0x0F0F0F0F;
        v = (v | (v << 2)) & 0x33333333;
        return (v | (v << 1)) & 0x55555555;
    }

    private void saveZones() {
        try {
            JSONArray l = new JSONArray();
            for (Zone z : zones) {
                JSONArray parts = new JSONArray();
                for (Area a : z.parts) {
                    JSONArray blocks = new JSONArray();
                    for (int b : a.blocks) {
                        blocks.put(b);
                    }
                    parts.put(new JSONObject().put("code", a.code).put("version", a.version).put("bytes", a.bytes).put("blocks", blocks));
                }
                l.put(new JSONObject().put("number", z.number).put("name", z.name).put("lat", list(z.lat)).put("lon", list(z.lon)).put("km", z.km)
                        .put("chosen", z.chosen()).put("parts", parts));
            }
            store.edit().putString("zones", l.toString()).apply();
        } catch (JSONException e) {
            throw new IllegalStateException(e);     // only for numbers that aren't finite
        }
    }

    private static JSONArray list(double[] v) throws JSONException {
        JSONArray l = new JSONArray();
        for (double d : v) {
            l.put(Math.rint(d * 1e5) / 1e5);
        }
        return l;
    }

    /** A list, or the single number that older versions saved. */
    private static double[] doubles(JSONObject o, String name) throws JSONException {
        JSONArray l = o.optJSONArray(name);
        if (l == null) {
            return new double[] {o.getDouble(name)};
        }
        double[] v = new double[l.length()];
        for (int i = 0; i < v.length; i++) {
            v[i] = l.getDouble(i);
        }
        return v;
    }

    /** A saved zone, or null when it can't be used with these maps any more. When its maps were deleted from the phone it stays as it is
     *  on the watch. codes are the countries that are here. */
    private Zone zone(JSONObject o, java.util.Set<String> codes) throws IOException, JSONException {
        Zone z = new Zone();
        z.name = o.getString("name");
        z.lat = doubles(o, "lat");
        z.lon = doubles(o, "lon");
        z.km = o.getInt("km");
        JSONArray parts = o.getJSONArray("parts");
        for (int i = 0; i < parts.length(); i++) {
            JSONObject q = parts.getJSONObject(i);
            Area p = null;
            for (Area a : areas) {
                if (a.code.equals(q.getString("code"))) {
                    p = new Area();
                    p.whole = a;
                }
            }
            String code = q.getString("code");
            if (p == null && code.matches("[A-Z]{2}F") && codes.contains(code.substring(0, 2))) {
                Zone whole = measure(z.name, z.lat, z.lon, z.km);       // the strip along the border gave way to its whole country
                z.parts.clear();
                z.parts.addAll(whole.parts);
                z.moved = true;
                break;
            }
            if (p == null) {
                p = new Area();
                p.missing = true;
                p.code = code;
                p.version = q.getInt("version");
                p.bytes = q.getLong("bytes");
                p.blocks = blocks(q);
                z.parts.add(p);
                continue;
            }
            p.code = p.whole.code;
            if (q.getInt("version") == p.whole.version) {
                p.version = p.whole.version;
                p.bytes = q.getLong("bytes");
                p.blocks = blocks(q);
            } else {                                // newer maps: the blocks are different ones now
                p = part(p.whole, z.lat, z.lon, z.km);
                if (p == null) {
                    continue;
                }
            }
            z.parts.add(p);
        }
        z.number = o.getInt("number");
        for (Area a : z.parts) {
            a.id = NUMBER * z.number + (a.missing ? Integer.parseInt(a.code, 36) : a.whole.id);     // as in tools/countries.py
            a.name = z.name;
            a.chosen = o.getBoolean("chosen");
            a.percent = store.getInt("percent" + a.id, -1);
        }
        return z.parts.isEmpty() ? null : z;
    }

    private static int[] blocks(JSONObject o) throws JSONException {
        JSONArray l = o.getJSONArray("blocks");
        int[] v = new int[l.length()];
        for (int i = 0; i < v.length; i++) {
            v[i] = l.getInt(i);
        }
        return v;
    }

    List<Area> all() {
        return areas;
    }

    synchronized long chosenBytes() {
        long n = 0;
        for (Area a : every()) {
            n += a.chosen ? a.bytes : 0;
        }
        return n;
    }

    /** Returns false when there is no room for it. One that is too large by itself is allowed: the watch then keeps the
     *  parts nearest to the runner in full detail, and exchanges them on the way. */
    synchronized boolean choose(Area a, boolean on) {
        if (on && chosenBytes() > 0 && chosenBytes() + a.bytes > ROOM) {
            return false;
        }
        a.chosen = on;
        changed = true;
        full = false;
        store.edit().putBoolean("chosen" + a.id, on).apply();
        return true;
    }

    /** True while the watch still has something to fetch or delete. */
    synchronized boolean pending() {
        for (Area a : every()) {
            if (a.chosen ? a.percent < 100 && !a.missing : a.percent >= 0) {
                return true;
            }
        }
        return false;
    }

    synchronized boolean isFull() {
        return full;
    }

    /** Junction and height files of the areas that touch a route. */
    List<MapData> dataFor(double south, double west, double north, double east) throws IOException {
        List<MapData> l = new ArrayList<MapData>();
        for (Area a : areas) {
            if (a.south < north && a.north > south && a.west < east && a.east > west) {
                l.add(data(a));
            }
        }
        return l;
    }

    /** Junctions and heights of a map; kept as long as there is memory for them. */
    MapData data(Area a) throws IOException {
        synchronized (data) {
            java.lang.ref.SoftReference<MapData> kept = data.get(a.code);
            MapData d = kept == null ? null : kept.get();
            if (d == null) {
                d = new MapData(files.open(a.code + ".geo"));
                data.put(a.code, new java.lang.ref.SoftReference<MapData>(d));
            }
            return d;
        }
    }

    /** Takes the watch's report: id.version.percent of each map, and "full" when it has no room. */
    synchronized void report(String text) {
        SharedPreferences.Editor e = store.edit();
        List<String> words = java.util.Arrays.asList(text.split(","));
        full = words.contains("full");
        for (Area a : every()) {
            int percent = -1;
            for (String w : words) {
                String[] p = w.split("\\.");
                if (p.length == 3 && p[0].equals("" + a.id)) {
                    percent = p[1].equals("" + a.version) ? Integer.parseInt(p[2]) : 0;
                }
            }
            if (percent != a.percent) {
                a.percent = percent;
                e.putInt("percent" + a.id, percent);
            }
        }
        e.apply();
        int before = zones.size();
        forgetZones();
        if (zones.size() != before) {
            saveZones();
        }
    }

    /** What belongs on the watch, as [[id, version], ...]. */
    synchronized JSONArray wanted() {
        changed = false;
        JSONArray l = new JSONArray();
        for (Area a : every()) {
            if (a.chosen && (!a.missing || a.percent >= 100)) {         // one without its maps can stay, but not be completed
                l.put(new JSONArray().put(a.id).put(a.version));
            }
        }
        return l;
    }

    synchronized boolean hasNews() {
        return changed;
    }

    synchronized JSONObject describe(int id) throws IOException, JSONException {
        Area a = find(id);
        if (a == null) {
            return null;
        }
        load(a);
        JSONArray levels = header.getJSONArray("levels");
        if (a.blocks != null) {
            JSONArray fewer = new JSONArray();
            int base = 0, k = 0;
            for (int l = 0; l < levels.length(); l++) {
                JSONObject level = new JSONObject(levels.getJSONObject(l).toString());
                JSONArray first = level.getJSONArray("first"), kept = new JSONArray();
                for (; k < a.blocks.length && a.blocks[k] < base + first.length(); k++) {
                    kept.put(first.getInt(a.blocks[k] - base));
                }
                base += first.length();
                fewer.put(level.put("first", kept));
            }
            levels = fewer;
        }
        return new JSONObject().put("id", a.id).put("v", a.version).put("name", a.name).put("levels", levels);
    }

    /** One block as text; half is 0 or 1 for a piece of it, or -1. */
    synchronized String block(int id, int n, int half) throws IOException, JSONException {
        Area a = find(id);
        if (a == null) {
            return null;
        }
        load(a);
        if (a.blocks != null) {
            n = n < 0 || n >= a.blocks.length ? -1 : a.blocks[n];
        }
        if (n < 0 || n >= starts.length - 1) {
            return null;
        }
        int size = (int) (starts[n + 1] - starts[n]), from = half == 1 ? size / 2 : 0, to = half == 0 ? size / 2 : size;
        byte[] b = new byte[to - from];
        DataInputStream in = new DataInputStream(files.open(a.code + ".map"));
        try {
            skip(in, starts[n] + from);
            in.readFully(b);
        } finally {
            in.close();
        }
        times[calls % times.length] = System.currentTimeMillis();
        sizes[calls % sizes.length] = b.length;
        calls++;
        return Base64.encodeToString(b, Base64.NO_WRAP);
    }

    /** Bytes per second over the last blocks, or 0 when nothing is going on. */
    synchronized double speed() {
        int k = Math.min(calls, times.length);
        if (k < 3) {
            return 0;
        }
        long first = times[(calls - k) % times.length], last = times[(calls - 1) % times.length];
        if (System.currentTimeMillis() - last > 20000 || last == first) {
            return 0;
        }
        double n = 0;
        for (int i = calls - k; i < calls - 1; i++) {
            n += sizes[i % sizes.length];
        }
        return n * 1000 / (last - first);
    }

    synchronized long bytesLeft() {
        long n = 0;
        for (Area a : every()) {
            n += a.chosen && !a.missing ? a.bytes * (100 - Math.max(0, a.percent)) / 100 : 0;
        }
        return n;
    }

    private Area find(int id) {
        for (Area a : every()) {
            if (a.id == id && a.chosen && !a.missing) {
                return a;
            }
        }
        return null;
    }

    static void skip(InputStream in, long n) throws IOException {
        while (n > 0) {
            long k = in.skip(n);
            if (k <= 0) {
                throw new IOException("short file");
            }
            n -= k;
        }
    }

    /** Reads the header of a map file; for a part of a zone, that of its department. */
    private void load(Area a) throws IOException, JSONException {
        if (a.whole != null) {
            a = a.whole;
        }
        if (open == a) {
            return;
        }
        DataInputStream in = new DataInputStream(files.open(a.code + ".map"));
        try {
            byte[] b = new byte[in.readInt()];
            in.readFully(b);
            header = new JSONObject(new String(b, "UTF-8"));
            JSONArray s = header.getJSONArray("sizes");
            starts = new long[s.length() + 1];
            starts[0] = 4 + b.length;
            for (int i = 0; i < s.length(); i++) {
                starts[i + 1] = starts[i] + s.getInt(i);
            }
            open = a;
        } finally {
            in.close();
        }
    }
}
