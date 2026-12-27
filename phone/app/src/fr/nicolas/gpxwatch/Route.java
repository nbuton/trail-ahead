package fr.nicolas.gpxwatch;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * A GPX prepared for the watch. The same steps as tools/gpx.py, which describes the point format; keep both alike.
 */
final class Route {
    private static final double WORLD = 1 << 25;
    static final int POINT = 10;        // bytes per point

    String name;
    int x0, y0, scale, unit, length, up;
    int[] climbs, turns;
    byte[] points;
    byte[] forks = new byte[0];         // see Forks.java

    static Route read(InputStream in, String fileName, MapShop shop) throws IOException {
        Gpx g = new Gpx();
        try {
            SAXParserFactory f = SAXParserFactory.newInstance();
            f.setNamespaceAware(true);
            f.newSAXParser().parse(new InputSource(in), g);
        } catch (SAXException e) {
            throw new IOException("Not a valid GPX file", e);
        } catch (javax.xml.parsers.ParserConfigurationException e) {
            throw new IOException(e);
        }
        List<double[]> raw = g.track.size() > 0 ? g.track : g.route;
        return planned(g.name == null || g.name.trim().isEmpty() ? fileName.replaceAll("(?i)\\.gpx$", "") : g.name, raw, shop);
    }

    /** A route from points {latitude, longitude, height}; without heights (NaN) they come from the maps. */
    static Route planned(String name, List<double[]> points, MapShop shop) throws IOException {
        List<double[]> p = new ArrayList<double[]>();
        for (double[] v : points) {
            double[] last = p.isEmpty() ? null : p.get(p.size() - 1);
            if (last == null || last[0] != v[0] || last[1] != v[1]) {
                p.add(v);
            }
        }
        if (p.size() < 2) {
            throw new IOException("No route here");
        }
        Route r = new Route();
        r.name = shortName(name);
        double south = 90, north = -90, west = 180, east = -180;
        for (double[] v : p) {
            south = Math.min(south, v[0]);
            north = Math.max(north, v[0]);
            west = Math.min(west, v[1]);
            east = Math.max(east, v[1]);
        }
        r.prepare(p, shop.dataFor(south, west, north, east), shop);
        return r;
    }

    /** A name that fits on the watch. */
    static String shortName(String name) {
        name = name.trim().replaceAll("\\s+", " ");
        return name.length() > 24 ? name.substring(0, 24).trim() : name;
    }

    private static final class Gpx extends DefaultHandler {
        final List<double[]> track = new ArrayList<double[]>(), route = new ArrayList<double[]>();
        String name;
        private double[] point;
        private boolean inRoute;
        private final ArrayDeque<String> path = new ArrayDeque<String>();
        private final StringBuilder text = new StringBuilder();

        @Override public InputSource resolveEntity(String publicId, String systemId) {
            return new InputSource(new java.io.StringReader(""));   // never load anything from outside the file
        }

        @Override public void startElement(String uri, String local, String q, Attributes a) throws SAXException {
            text.setLength(0);
            if (local.equals("trkpt") || local.equals("rtept")) {
                try {
                    point = new double[] {Double.parseDouble(a.getValue("lat")), Double.parseDouble(a.getValue("lon")), Double.NaN};
                } catch (RuntimeException e) {
                    throw new SAXException("bad point", e);
                }
                (local.equals("trkpt") ? track : route).add(point);
            }
            inRoute = local.equals("trk") || local.equals("rte") || (inRoute && !local.equals("gpx"));
            path.push(local);
        }

        @Override public void characters(char[] c, int from, int n) {
            text.append(c, from, n);
        }

        @Override public void endElement(String uri, String local, String q) {
            path.pop();
            String parent = path.peek();
            if (local.equals("name") && name == null && ("trk".equals(parent) || "rte".equals(parent))) {
                name = text.toString();
            } else if (local.equals("ele") && point != null) {
                try {
                    point[2] = Double.parseDouble(text.toString().trim());
                } catch (NumberFormatException e) {
                    point[2] = Double.NaN;
                }
            } else if (local.equals("trkpt") || local.equals("rtept")) {
                point = null;
            }
        }
    }

    private void prepare(List<double[]> p, List<MapData> maps, MapShop shop) throws IOException {
        int n = p.size();
        double[] la = new double[n], lo = new double[n], z = new double[n], x = new double[n], y = new double[n], d = new double[n];
        double mean = 0;
        int missing = 0;
        for (int i = 0; i < n; i++) {
            la[i] = p.get(i)[0];
            lo[i] = p.get(i)[1];
            z[i] = p.get(i)[2];
            missing += Double.isNaN(z[i]) ? 1 : 0;
            double s = Math.sin(Math.toRadians(la[i]));
            x[i] = (lo[i] / 360 + .5) * WORLD;
            y[i] = (.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * WORLD;
            mean += la[i] / n;
        }
        double m = 40075016.7 / WORLD * Math.cos(Math.toRadians(mean));
        for (int i = 1; i < n; i++) {
            d[i] = d[i - 1] + Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]) * m;
        }
        double total = d[n - 1];

        // heights every 10 m
        boolean own = missing <= .2 * n;
        double[] hd, hz;
        if (own) {
            hd = new double[n - missing];
            hz = new double[n - missing];
            for (int i = 0, k = 0; i < n; i++) {
                if (!Double.isNaN(z[i])) {
                    hd[k] = d[i];
                    hz[k++] = z[i];
                }
            }
        } else {
            hd = range(total, 20);
            hz = new double[hd.length];
            for (int i = 0; i < hd.length; i++) {
                double h = height(maps, interp(hd[i], d, la), interp(hd[i], d, lo));
                hz[i] = Double.isNaN(h) ? 0 : h;
            }
        }
        double[] t10 = range(total + 10, 10), prof = new double[t10.length];
        for (int i = 0; i < prof.length; i++) {
            prof[i] = interp(t10[i], hd, hz);
        }
        prof = smooth(prof, own ? 4 : 9);
        double[] climbed = new double[prof.length];      // climb so far, ignoring wobbles below 3 m
        double ref = prof[0];
        for (int i = 1; i < prof.length; i++) {
            climbed[i] = climbed[i - 1];
            if (prof[i] - ref >= 3) {
                climbed[i] += prof[i] - ref;
                ref = prof[i];
            } else {
                ref = Math.min(ref, prof[i]);
            }
        }

        turns = findTurns(d, x, y, la, lo, total, maps);
        climbs = findClimbs(prof);

        // thin out the points, but keep one at least every 60 m, or as close as 4000 points allow on a very long route
        double tolerance = 1.5, gap = Math.max(60, total / 3900);
        double[] at;
        while (true) {
            BitSet keep = simplify(x, y, tolerance / m);
            List<Double> a = new ArrayList<Double>();
            a.add(0.0);
            for (int i = keep.nextSetBit(1); i >= 0; i = keep.nextSetBit(i + 1)) {
                double from = a.get(a.size() - 1);
                int parts = (int) Math.ceil((d[i] - from) / gap - 1e-9);
                for (int k = 1; k <= parts; k++) {
                    double v = Math.rint((from + (d[i] - from) * k / parts) * 10) / 10;
                    if (v > a.get(a.size() - 1)) {
                        a.add(v);
                    }
                }
            }
            if (a.size() <= 4000) {
                at = new double[a.size()];
                for (int i = 0; i < at.length; i++) {
                    at[i] = a.get(i);
                }
                break;
            }
            tolerance *= 1.4;
        }
        int c = at.length;
        double[] px = new double[c], py = new double[c];
        double left = 1e12, top = 1e12, right = 0, bottom = 0;
        for (int i = 0; i < c; i++) {
            px[i] = interp(at[i], d, x);
            py[i] = interp(at[i], d, y);
            left = Math.min(left, px[i]);
            right = Math.max(right, px[i]);
            top = Math.min(top, py[i]);
            bottom = Math.max(bottom, py[i]);
        }
        x0 = (int) left;
        y0 = (int) top;
        scale = Math.max(1, (int) Math.ceil(Math.max(right - x0, bottom - y0) / 65535));
        unit = Math.max(2, (int) Math.ceil(at[c - 1] / 65000));
        length = (int) at[c - 1];
        up = (int) climbed[climbed.length - 1];
        points = new byte[c * POINT];
        for (int i = 0; i < c; i++) {
            put(i, 0, (int) ((px[i] - x0) / scale));
            put(i, 2, (int) ((py[i] - y0) / scale));
            put(i, 4, (int) (at[i] / unit));
            put(i, 6, (int) Math.rint(interp(at[i], t10, prof)));
            put(i, 8, (int) Math.rint(interp(at[i], t10, climbed)));
        }
        List<double[]> junctions = new ArrayList<double[]>();
        Ways ways = shop.ways(x, y, 90 / m, maps, junctions);
        forks = Forks.pack(Forks.find(d, x, y, m, ways, junctions), unit);
    }

    private void put(int i, int at, int v) {
        points[i * POINT + at] = (byte) v;
        points[i * POINT + at + 1] = (byte) (v >> 8);
    }

    int get(int i, int at) {
        return (points[i * POINT + at] & 255) | (points[i * POINT + at + 1] & 255) << 8;
    }

    private static double height(List<MapData> maps, double la, double lo) {
        for (MapData m : maps) {
            if (m.covers(la, lo)) {
                return m.height(la, lo);
            }
        }
        return Double.NaN;
    }

    /** True at a path junction; clear is the answer where there is no map. */
    private static boolean junction(List<MapData> maps, double la, double lo, boolean clear) {
        boolean known = false;
        for (MapData m : maps) {
            if (m.junctionNear(la, lo, 18)) {
                return true;
            }
            known |= m.covers(la, lo);
        }
        return !known && clear;
    }

    /** Changes of direction, measured 20 m before and after, at path junctions: distance, angle, ... */
    private static int[] findTurns(double[] d, double[] x, double[] y, double[] la, double[] lo, double total, List<MapData> maps) {
        double[] t = range(total, 4);
        int k = 5, n = t.length - 2 * k;
        List<Integer> out = new ArrayList<Integer>();
        if (n < 1) {
            return new int[0];
        }
        double[] px = new double[t.length], py = new double[t.length], angle = new double[n];
        for (int i = 0; i < t.length; i++) {
            px[i] = interp(t[i], d, x);
            py[i] = interp(t[i], d, y);
        }
        for (int i = 0; i < n; i++) {
            double ax = px[i + k] - px[i], ay = py[i + k] - py[i], cx = px[i + 2 * k] - px[i + k], cy = py[i + 2 * k] - py[i + k];
            angle[i] = Math.toDegrees(Math.atan2(ax * cy - ay * cx, ax * cx + ay * cy));
        }
        double last = -100;
        for (int i = 0; i < n; i++) {
            if (Math.abs(angle[i]) < 35) {
                continue;
            }
            int best = i;
            int j = i;
            while (j + 1 < n && Math.abs(angle[j + 1]) >= 35 && angle[j + 1] * angle[i] > 0) {
                j++;
                if (Math.abs(angle[j]) > Math.abs(angle[best])) {
                    best = j;
                }
            }
            double at = t[best + k];
            boolean ok = junction(maps, interp(at, d, la), interp(at, d, lo), Math.abs(angle[best]) >= 60);
            if (ok && at - last >= 25) {
                out.add((int) at);
                out.add((int) Math.rint(angle[best]));
                last = (int) at;
            }
            i = j;
        }
        return ints(out);
    }

    /** Climbs from a profile sampled every 10 m: start, end, height gain, average %, steepest %, ... */
    private static int[] findClimbs(double[] z) {
        int n = z.length, lo = 0, hi = 0, dir = 0;
        List<Integer> piv = new ArrayList<Integer>(), out = new ArrayList<Integer>();
        piv.add(0);
        for (int j = 1; j < n; j++) {
            if (z[j] > z[hi]) { hi = j; }
            if (z[j] < z[lo]) { lo = j; }
            if (dir != -1 && z[hi] - z[j] > 8) {
                piv.add(hi);
                dir = -1;
                lo = hi = j;
            } else if (dir != 1 && z[j] - z[lo] > 8) {
                piv.add(lo);
                dir = 1;
                lo = hi = j;
            }
        }
        piv.add(n - 1);
        double[] s = smooth(z, 3);
        for (int k = 0; k + 1 < piv.size(); k++) {
            int a = piv.get(k), b = piv.get(k + 1);
            if (z[b] - z[a] < 10) {
                continue;
            }
            while (b - a > 10 && z[a + 10] - z[a] < 2) { a++; }     // leave out the flat start and end
            while (b - a > 10 && z[b] - z[b - 10] < 2) { b--; }
            double h = z[b] - z[a], l = (b - a) * 10, steep = 0;
            if (h < 10 || l == 0 || h / l < .03) {
                continue;
            }
            for (int i = a; i <= b; i++) {
                int before = Math.max(0, i - 1), after = Math.min(n - 1, i + 1);
                steep = Math.max(steep, (s[after] - s[before]) / (after - before) * 10);
            }
            for (double v : new double[] {a * 10, b * 10, h, 100 * h / l, Math.max(1, steep)}) {
                out.add((int) Math.rint(v));
            }
        }
        return ints(out);
    }

    private static BitSet simplify(double[] x, double[] y, double tolerance) {
        BitSet keep = new BitSet();
        keep.set(0);
        keep.set(x.length - 1);
        ArrayDeque<int[]> todo = new ArrayDeque<int[]>();
        todo.push(new int[] {0, x.length - 1});
        while (!todo.isEmpty()) {
            int[] s = todo.pop();
            int a = s[0], b = s[1], best = -1;
            double vx = x[b] - x[a], vy = y[b] - y[a], n = vx * vx + vy * vy, far = tolerance;
            for (int i = a + 1; i < b; i++) {
                double wx = x[i] - x[a], wy = y[i] - y[a];
                double t = n > 0 ? Math.max(0, Math.min(1, (wx * vx + wy * vy) / n)) : 0;
                double e = Math.hypot(wx - t * vx, wy - t * vy);
                if (e > far) {
                    far = e;
                    best = i;
                }
            }
            if (best > 0) {
                keep.set(best);
                todo.push(new int[] {a, best});
                todo.push(new int[] {best, b});
            }
        }
        return keep;
    }

    private static double[] range(double end, double step) {
        double[] r = new double[Math.max(1, (int) Math.ceil(end / step))];
        for (int i = 0; i < r.length; i++) {
            r[i] = i * step;
        }
        return r;
    }

    private static double[] smooth(double[] z, double sigma) {
        int n = (int) (4 * sigma + .5);
        double[] k = new double[2 * n + 1], out = new double[z.length];
        double sum = 0;
        for (int i = -n; i <= n; i++) {
            sum += k[i + n] = Math.exp(-.5 * (i / sigma) * (i / sigma));
        }
        for (int i = 0; i < z.length; i++) {
            for (int j = -n; j <= n; j++) {
                out[i] += z[Math.max(0, Math.min(z.length - 1, i + j))] * k[j + n] / sum;
            }
        }
        return out;
    }

    static double interp(double v, double[] x, double[] y) {
        int a = 0, b = x.length - 1;
        if (v <= x[0]) { return y[0]; }
        if (v >= x[b]) { return y[b]; }
        while (b - a > 1) {
            int m = (a + b) >>> 1;
            if (x[m] <= v) { a = m; } else { b = m; }
        }
        return y[a] + (y[b] - y[a]) * (v - x[a]) / (x[b] - x[a]);
    }

    private static int[] ints(List<Integer> l) {
        int[] r = new int[l.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = l.get(i);
        }
        return r;
    }
}
