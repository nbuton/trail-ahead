package fr.nicolas.gpxwatch;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;

/** The paths and roads of the most detailed map level, read from the packed map cells (tools/codec.py of the watch app
 *  describes the format). Coordinates are map units: 1 << 25 of them go round the world. */
final class Ways {
    static final int CELL = 10;             // a cell is 1 << 10 units wide
    private static final int FIRST = 13, END = 31, BITS = 11;    // the kinds from footpath to motorway are ways
    private static int[][] tables;          // for every possible next 11 bits: x + 128 << 16 | y + 128 << 8 | length, or -(...)

    /** One way inside a cell. */
    static final class Way {
        final double[] x, y;
        private double left = 1e12, top = 1e12, right = -1e12, bottom = -1e12;

        Way(double[] x, double[] y) {
            this.x = x;
            this.y = y;
            for (int i = 0; i < x.length; i++) {
                left = Math.min(left, x[i]);
                right = Math.max(right, x[i]);
                top = Math.min(top, y[i]);
                bottom = Math.max(bottom, y[i]);
            }
        }
    }

    private final Map<Long, List<Way>> cells = new HashMap<Long, List<Way>>();

    static synchronized void prepare(InputStream steps) throws IOException {
        if (tables != null) {
            steps.close();
            return;
        }
        int[][] all = new int[3][1 << BITS];
        try {
            JSONArray lists = new JSONArray(new String(Library.bytes(steps), "UTF-8"));
            for (int k = 0; k < 3; k++) {
                int to = 0;
                for (int i = 0; i < lists.getJSONArray(k).length(); i++) {
                    JSONArray code = lists.getJSONArray(k).getJSONArray(i);
                    int length = code.getInt(0), a = code.getInt(1), b = code.getInt(2);
                    int v = a >= 1000 ? -((a - 1000) << 16 | b << 8 | length) : (a + 128) << 16 | (b + 128) << 8 | length;
                    Arrays.fill(all[k], to, to + (1 << (BITS - length)), v);
                    to += 1 << (BITS - length);
                }
            }
        } catch (JSONException e) {
            throw new IOException(e);
        }
        tables = all;
    }

    private static long key(int cx, int cy) {
        return (long) cx << 32 | cy;
    }

    /** Reads the ways of one cell; b holds the cell from `at` on, after its length. */
    void read(int cx, int cy, byte[] b, int at) {
        List<Way> l = cells.get(key(cx, cy));
        if (l == null) {
            cells.put(key(cx, cy), l = new ArrayList<Way>());
        }
        final List<Way> found = l;
        final double step = (1 << CELL) / 510.0, ox = (double) cx * (1 << CELL), oy = (double) cy * (1 << CELL);
        decode(b, at, new Shapes() {
            @Override public void add(int kind, int n, int[] x, int[] y) {
                if (kind < FIRST) {
                    return;
                }
                double[] px = new double[n], py = new double[n];
                for (int i = 0; i < n; i++) {
                    px[i] = ox + x[i] * step;
                    py[i] = oy + y[i] * step;
                }
                found.add(new Way(px, py));
            }
        });
    }

    /** Takes the shapes of a cell one by one. */
    interface Shapes {
        /** The first n numbers of x and y are the points, 0 to 510 across the cell. The arrays are used again afterwards. */
        void add(int kind, int n, int[] x, int[] y);
    }

    /** Unpacks the cell that starts at `at`, after its length, and returns where its labels start. */
    static int decode(byte[] b, int at, Shapes to) {
        Bits s = new Bits(b, at);
        int[] px = new int[256], py = new int[256];
        int kind = -1;
        while (true) {
            if (s.take(1) == 0) {
                kind = s.take(5);
                if (kind == END) {
                    return (int) (s.at + 7 >> 3);
                }
            }
            int z = s.take(3), n = (1 << z) + s.take(z), x = s.take(9), y = s.take(9);
            int[] table = tables[kind < 8 ? 0 : kind < 10 ? 1 : 2];
            px[0] = x;
            py[0] = y;
            for (int i = 1; i < n; i++) {
                int v = table[s.peek(BITS)];
                if (v > 0) {
                    s.take(v & 255);
                    x += (v >> 16) - 128;
                    y += (v >> 8 & 255) - 128;
                } else {
                    v = -v;
                    s.take(v & 255);
                    x += s.signed(v >> 16);
                    y += s.signed(v >> 8 & 255);
                }
                px[i] = x;
                py[i] = y;
            }
            to.add(kind, n, px, py);
        }
    }

    boolean has(int cx, int cy) {
        return cells.containsKey(key(cx, cy));
    }

    /** The ways that may come within a distance of a place. */
    List<Way> near(double x, double y, double units) {
        List<Way> l = new ArrayList<Way>();
        for (int i = (int) (x - units) >> CELL; i <= (int) (x + units) >> CELL; i++) {
            for (int j = (int) (y - units) >> CELL; j <= (int) (y + units) >> CELL; j++) {
                List<Way> c = cells.get(key(i, j));
                for (int k = 0; c != null && k < c.size(); k++) {
                    Way w = c.get(k);
                    if (w.left <= x + units && w.right >= x - units && w.top <= y + units && w.bottom >= y - units) {
                        l.add(w);
                    }
                }
            }
        }
        return l;
    }

    private static final class Bits {
        private final byte[] b;
        private long at;                    // in bits
        Bits(byte[] b, int from) { this.b = b; at = 8L * from; }

        int peek(int n) {
            int v = 0, p = (int) (at >> 3);
            for (int i = 0; i < 4; i++) {
                v = v << 8 | (p + i < b.length ? b[p + i] & 255 : 0);
            }
            return n == 0 ? 0 : v << (int) (at & 7) >>> (32 - n);
        }

        int take(int n) {
            int v = peek(n);
            at += n;
            return v;
        }

        int signed(int n) {
            if (n == 0) {
                return 0;
            }
            int v = 1 << (n - 1) | take(n - 1);
            return take(1) == 1 ? -v : v;
        }
    }
}
