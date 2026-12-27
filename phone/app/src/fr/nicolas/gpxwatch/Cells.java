package fr.nicolas.gpxwatch;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Unpacked cells of the installed maps, for drawing them on the phone. The last ones used stay in memory.
 *  The format is described in tools/pack.py and tools/codec.py of the watch app. */
final class Cells {
    private static final int KEEP = 6000000;        // numbers in memory, 2 bytes each

    static final class Cell {
        int map;                                    // which map it comes from; along a border two of them have the same place
        double x, y, size;                          // left, top and width in map units
        int[] kinds;                                // of the shapes, in drawing order
        short[][] points;                           // x, y, x, y ... of each, 0 to 510 across the cell
        final List<Label> labels = new ArrayList<Label>();
        int numbers;
    }

    static final class Label {
        int kind;                                   // 100 to 107: town, village, hamlet, peak, water, wood, road, height
        double x, y;                                // map units
        String text;
    }

    /** The table of contents of one map file. */
    private static final class Pack {
        final int number;
        final int[] bits, ox, oy, base;
        final int[][] first;
        final long[] starts;

        Pack(int number, int levels, int blocks) {
            this.number = number;
            bits = new int[levels];
            ox = new int[levels];
            oy = new int[levels];
            base = new int[levels];
            first = new int[levels][];
            starts = new long[blocks + 1];
        }
    }

    private final MapShop shop;
    private final Map<String, Pack> packs = new HashMap<String, Pack>();
    private final LinkedHashMap<Long, Cell> cells = new LinkedHashMap<Long, Cell>(256, .75f, true);
    private int numbers;

    Cells(MapShop shop) {
        this.shop = shop;
    }

    /** The cells of a level (0 is the most detailed) that touch a rectangle in map units. */
    synchronized List<Cell> in(int level, double left, double top, double right, double bottom) throws IOException {
        List<Cell> found = new ArrayList<Cell>();
        for (MapShop.Area a : shop.at(MapShop.lat(bottom), MapShop.lon(left), MapShop.lat(top), MapShop.lon(right))) {
            try {
                read(a, level, left, top, right, bottom, found);
            } catch (JSONException e) {
                throw new IOException(e);
            }
        }
        while (numbers > KEEP) {
            Map.Entry<Long, Cell> oldest = cells.entrySet().iterator().next();
            numbers -= oldest.getValue().numbers;
            cells.remove(oldest.getKey());
        }
        return found;
    }

    private void read(MapShop.Area a, int level, double left, double top, double right, double bottom, List<Cell> found) throws IOException, JSONException {
        Pack p = pack(a);
        int bits = p.bits[level];
        TreeMap<Integer, List<int[]>> blocks = new TreeMap<Integer, List<int[]>>();     // what is missing, in the order of the file
        for (int cx = Math.max(p.ox[level], (int) left >> bits); cx <= (int) right >> bits; cx++) {
            for (int cy = Math.max(p.oy[level], (int) top >> bits); cy <= (int) bottom >> bits; cy++) {
                if (cx - p.ox[level] > 32767 || cy - p.oy[level] > 32767) {
                    continue;
                }
                int key = MapShop.spread(cx - p.ox[level]) | MapShop.spread(cy - p.oy[level]) << 1;
                Cell c = cells.get(id(p, level, key));
                if (c != null) {
                    found.add(c);
                    continue;
                }
                int n = Arrays.binarySearch(p.first[level], key);
                n = n < 0 ? -n - 2 : n;
                if (n >= 0) {
                    List<int[]> l = blocks.get(p.base[level] + n);
                    if (l == null) {
                        blocks.put(p.base[level] + n, l = new ArrayList<int[]>());
                    }
                    l.add(new int[] {key, cx, cy});
                }
            }
        }
        if (blocks.isEmpty()) {
            return;
        }
        DataInputStream in = new DataInputStream(new BufferedInputStream(shop.file(a.code + ".map"), 16384));
        try {
            long at = 0;
            for (Map.Entry<Integer, List<int[]>> e : blocks.entrySet()) {
                int n = e.getKey();
                MapShop.skip(in, p.starts[n] - at);
                byte[] b = new byte[(int) (p.starts[n + 1] - p.starts[n])];
                in.readFully(b);
                at = p.starts[n + 1];
                Map<Integer, Integer> where = new HashMap<Integer, Integer>();
                for (int c = u16(b, 0), t = 2; c > 0; c--, t += 6) {
                    where.put(u16(b, t) | u16(b, t + 2) << 16, u16(b, t + 4));
                }
                for (int[] want : e.getValue()) {
                    Integer from = where.get(want[0]);
                    Cell c = from == null ? new Cell() : unpack(b, from, want[1], want[2], bits);   // a place without anything is remembered too
                    c.map = p.number;
                    cells.put(id(p, level, want[0]), c);
                    c.numbers += 32;
                    numbers += c.numbers;
                    found.add(c);
                }
            }
        } finally {
            in.close();
        }
    }

    private static Cell unpack(byte[] b, int at, int cx, int cy, int bits) throws IOException {
        final Cell c = new Cell();
        c.size = 1 << bits;
        c.x = cx * c.size;
        c.y = cy * c.size;
        final List<short[]> points = new ArrayList<short[]>();
        final List<Integer> kinds = new ArrayList<Integer>();
        int end = at + 2 + u16(b, at);
        int k = Ways.decode(b, at + 2, new Ways.Shapes() {
            @Override public void add(int kind, int n, int[] x, int[] y) {
                short[] p = new short[2 * n];
                for (int i = 0; i < n; i++) {
                    p[2 * i] = (short) x[i];
                    p[2 * i + 1] = (short) y[i];
                }
                points.add(p);
                kinds.add(kind);
                c.numbers += p.length + 8;
            }
        });
        c.points = points.toArray(new short[0][]);
        c.kinds = new int[c.points.length];
        for (int i = 0; i < c.kinds.length; i++) {
            c.kinds[i] = kinds.get(i);
        }
        while (k + 4 <= end) {
            Label l = new Label();
            l.kind = b[k] & 255;
            int n = b[k + 1] & 255;
            l.x = c.x + (b[k + 2] & 255) * c.size / 255;
            l.y = c.y + (b[k + 3] & 255) * c.size / 255;
            l.text = new String(b, k + 4, Math.max(0, Math.min(n - 2, end - k - 4)), "UTF-8");
            c.labels.add(l);
            c.numbers += 40;
            k += 2 + n;
        }
        return c;
    }

    private Pack pack(MapShop.Area a) throws IOException, JSONException {
        String name = a.code + " " + a.version;
        Pack p = packs.get(name);
        if (p != null) {
            return p;
        }
        Ways.prepare(shop.file(MapShop.STEPS));
        DataInputStream in = new DataInputStream(shop.file(a.code + ".map"));
        try {
            byte[] b = new byte[in.readInt()];
            in.readFully(b);
            JSONObject header = new JSONObject(new String(b, "UTF-8"));
            JSONArray levels = header.getJSONArray("levels"), sizes = header.getJSONArray("sizes");
            p = new Pack(packs.size(), levels.length(), sizes.length());
            for (int l = 0, base = 0; l < levels.length(); l++) {
                JSONObject o = levels.getJSONObject(l);
                JSONArray first = o.getJSONArray("first");
                p.bits[l] = o.getInt("cell");
                p.ox[l] = o.getInt("ox");
                p.oy[l] = o.getInt("oy");
                p.base[l] = base;
                p.first[l] = new int[first.length()];
                for (int i = 0; i < first.length(); i++) {
                    p.first[l][i] = first.getInt(i);
                }
                base += first.length();
            }
            p.starts[0] = 4 + b.length;
            for (int i = 0; i < sizes.length(); i++) {
                p.starts[i + 1] = p.starts[i] + sizes.getInt(i);
            }
        } finally {
            in.close();
        }
        packs.put(name, p);
        return p;
    }

    private static long id(Pack p, int level, int key) {
        return (long) p.number << 34 | (long) level << 32 | key;
    }

    private static int u16(byte[] b, int at) {
        return b[at] & 255 | (b[at + 1] & 255) << 8;
    }
}
