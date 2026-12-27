package fr.nicolas.gpxwatch;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Finds a way on foot between two places, on the paths and roads of the offline maps. No internet needed.
 *
 * The maps are made for drawing: they hold lines, not a network. So the lines are tied together here, where they share an end, at the
 * junctions of the .geo files, and where the maps of two departments overlap. The maps don't say what is private or closed.
 */
final class Router {
    static final double FARTHEST = 60000;       // metres in a straight line
    private static final int FOOT = 13, SERVICE = 16, MOTORWAY = 21, KINDS = 22;       // the kinds of tools/pack.py
    private static final double STEP = (1 << Ways.CELL) / 510.0;
    private static final int TILE = 2;          // cells are read in squares of 1 << 2 by 1 << 2
    private static final int MOST_TILES = 700;  // in memory; about 7000 square kilometres
    private static final double TOUCH = 3.5;    // metres; the simplified lines miss a junction by a metre or two
    private static final double REACH = 400;    // metres from a chosen place to the first path
    private static final double AWAY = 5;       // a metre beside the paths, at the start and the end, counts as so many
    // a metre on each kind, from footpath to primary road, counts as so many
    private static final double[] CALM = {1, 1, 1, 1.15, 1.25, 1.8, 2.6, 4}, SHORT = {1, 1, 1, 1, 1, 1.05, 1.2, 1.5};

    /** No way was found; far is true when the places are too far apart to look for one. */
    static final class NoWay extends IOException {
        final boolean far;
        NoWay(boolean far) { this.far = far; }
    }

    private static final class Node {
        final double x, y;
        final List<Edge> edges = new ArrayList<Edge>(4);
        double cost;                            // from the start, in the search that `search` numbers
        int search;
        boolean done;
        Edge by;
        Node(double x, double y) { this.x = x; this.y = y; }
    }

    /** A line of the map: the points as they are in its cell, because a city has millions of them. */
    private static final class Line {
        final short[] points;                   // x, y, x, y ... 0 to 510 across the cell
        final int left, top;                    // of the cell, in map units
        final byte map, kind;
        private final short west, north, east, south;           // its bounds, as the points
        List<Tie> ties = new ArrayList<Tie>(4); // where it is tied to others; only until its edges are made

        Line(short[] points, int left, int top, int map, int kind) {
            this.points = points;
            this.left = left;
            this.top = top;
            this.map = (byte) map;
            this.kind = (byte) kind;
            short w = 510, n = 510, e = 0, s = 0;
            for (int i = 0; i < points.length; i += 2) {
                w = (short) Math.min(w, points[i]);
                e = (short) Math.max(e, points[i]);
                n = (short) Math.min(n, points[i + 1]);
                s = (short) Math.max(s, points[i + 1]);
            }
            west = w;
            north = n;
            east = e;
            south = s;
        }

        /** False when a place is farther away than `most` for certain. */
        boolean near(double px, double py, double most) {
            double u = (px - left) / STEP, v = (py - top) / STEP, d = most / STEP;
            return u >= west - d && u <= east + d && v >= north - d && v <= south + d;
        }

        int last() {
            return points.length / 2 - 1;
        }

        double x(int i) {
            return left + points[2 * i] * STEP;
        }

        double y(int i) {
            return top + points[2 * i + 1] * STEP;
        }

        double x(double at) {
            int i = Math.min((int) at, last() - 1);
            return x(i) + (x(i + 1) - x(i)) * (at - i);
        }

        double y(double at) {
            int i = Math.min((int) at, last() - 1);
            return y(i) + (y(i + 1) - y(i)) * (at - i);
        }
    }

    /** A piece of a line between two nodes, or the straight step from a chosen place to a line. */
    private static final class Edge {
        final Node a, b;
        final Line line;                        // null for a step beside the paths
        final float from, to;                   // where on the line it starts and ends, see Tie
        final float length;                     // map units

        Edge(Node a, Node b, Line line, double from, double to) {
            this.a = a;
            this.b = b;
            this.line = line;
            this.from = (float) from;
            this.to = (float) to;
            double l = 0, x = a.x, y = a.y;
            for (int i = first(); line != null && i <= last(); i++) {
                l += Math.hypot(line.x(i) - x, line.y(i) - y);
                x = line.x(i);
                y = line.y(i);
            }
            length = (float) (l + Math.hypot(b.x - x, b.y - y));
        }

        /** The first and the last point of the line strictly between the ends. */
        int first() {
            return (int) from + 1;
        }

        int last() {
            return (int) Math.ceil(to) - 1;
        }
    }

    private static final class Tie {
        final float at;                         // number of the point before it, and the part of the way to the next one
        final Node node;
        Tie(double at, Node node) { this.at = (float) at; this.node = node; }
    }

    private final MapShop shop;
    private final Cells cells;
    private int version;
    private final Map<Long, List<Edge>> tiles = new HashMap<Long, List<Edge>>();
    private final Map<Long, Node> ends = new HashMap<Long, Node>(), junctions = new HashMap<Long, Node>();
    private int searches;

    Router(MapShop shop, Cells cells) {
        this.shop = shop;
        this.cells = cells;
    }

    /** The points {latitude, longitude, no height} of a way; calm avoids roads with traffic, even when that is longer. */
    synchronized List<double[]> find(double lat1, double lon1, double lat2, double lon2, boolean calm) throws IOException {
        if (version != shop.version() || tiles.size() > MOST_TILES) {
            forget();
            version = shop.version();
        }
        double x1 = MapShop.x(lon1), y1 = MapShop.y(lat1), x2 = MapShop.x(lon2), y2 = MapShop.y(lat2);
        double m = 40075016.7 / (1 << 25) * Math.cos(Math.toRadians((lat1 + lat2) / 2)), straight = Math.hypot(x2 - x1, y2 - y1) * m;
        if (straight > FARTHEST) {
            throw new NoWay(true);
        }
        double[] weight = calm ? CALM : SHORT;
        List<Edge> added = new ArrayList<Edge>();
        Node from = new Node(x1, y1), to = new Node(x2, y2);
        try {
            tie(from, to, m, added);
            Edge last = search(from, to, m, weight, Math.max(2.5 * straight, straight + 12000) / m);
            if (last == null) {
                throw new NoWay(false);
            }
            return points(from, to);
        } finally {
            for (Edge e : added) {
                e.a.edges.remove(e);
                e.b.edges.remove(e);
            }
        }
    }

    /** Gives the memory back. */
    synchronized void forget() {
        tiles.clear();
        ends.clear();
        junctions.clear();
    }

    private Edge search(Node from, Node to, double m, double[] weight, double most) throws IOException {
        final int number = ++searches;
        PriorityQueue<Object[]> open = new PriorityQueue<Object[]>(1024, new Comparator<Object[]>() {
            @Override public int compare(Object[] a, Object[] b) { return Double.compare((Double) a[0], (Double) b[0]); }
        });
        from.search = number;
        from.cost = 0;
        from.done = false;
        from.by = null;
        open.add(new Object[] {0.0, from});
        while (!open.isEmpty()) {
            Node n = (Node) open.poll()[1];
            if (n.done && n.search == number) {
                continue;
            }
            n.done = true;
            if (n == to) {
                return n.by;
            }
            load(n.x, n.y, n.x, n.y, 4 / m);        // so that all its ways are known
            for (Edge e : n.edges) {
                double each = e.line == null ? AWAY : weight[e.line.kind - FOOT];
                Node o = e.a == n ? e.b : e.a;
                double cost = n.cost + e.length * each, left = Math.hypot(o.x - to.x, o.y - to.y);
                if (o.search == number && (o.done || o.cost <= cost) || Math.hypot(o.x - from.x, o.y - from.y) + left > most) {
                    continue;
                }
                o.search = number;
                o.done = false;
                o.cost = cost;
                o.by = e;
                open.add(new Object[] {cost + left, o});
            }
        }
        return null;
    }

    /** The way that was found, without the steps from the chosen places to the paths. */
    private static List<double[]> points(Node from, Node to) {
        List<Edge> way = new ArrayList<Edge>();
        for (Node n = to; n != from; n = n.by.a == n ? n.by.b : n.by.a) {
            way.add(n.by);
        }
        Collections.reverse(way);
        List<double[]> l = new ArrayList<double[]>();
        Node at = from;
        for (Edge e : way) {
            boolean ahead = e.a == at;
            at = ahead ? e.b : e.a;
            if (e.line == null) {
                continue;
            }
            add(l, ahead ? e.a.x : e.b.x, ahead ? e.a.y : e.b.y);
            for (int i = e.first(); i <= e.last(); i++) {
                int k = ahead ? i : e.first() + e.last() - i;
                add(l, e.line.x(k), e.line.y(k));
            }
            add(l, at.x, at.y);
        }
        return l;
    }

    private static void add(List<double[]> l, double x, double y) {
        l.add(new double[] {MapShop.lat(y), MapShop.lon(x), Double.NaN});
    }

    /** Ties the two chosen places to the ways around them; the search picks the ones that lead somewhere. */
    private void tie(Node from, Node to, double m, List<Edge> added) throws IOException {
        Map<Line, List<Tie>> on = new HashMap<Line, List<Tie>>();
        for (Node place : new Node[] {from, to}) {
            double reach = REACH / m;
            load(place.x, place.y, place.x, place.y, reach);
            Set<Line> seen = new HashSet<Line>();
            List<Object[]> near = new ArrayList<Object[]>();
            int left = (int) (place.x - reach) >> Ways.CELL + TILE, right = (int) (place.x + reach) >> Ways.CELL + TILE;
            int top = (int) (place.y - reach) >> Ways.CELL + TILE, bottom = (int) (place.y + reach) >> Ways.CELL + TILE;
            for (int tx = left; tx <= right; tx++) {
                for (int ty = top; ty <= bottom; ty++) {
                    for (Edge e : tiles.get(key(tx, ty))) {
                        double[] p = seen.add(e.line) ? nearest(e.line, place.x, place.y, reach) : null;
                        if (p != null) {
                            near.add(new Object[] {p[1], p[0], e.line});
                        }
                    }
                }
            }
            if (near.isEmpty()) {
                throw new NoWay(false);
            }
            Collections.sort(near, new Comparator<Object[]>() {
                @Override public int compare(Object[] a, Object[] b) { return Double.compare((Double) a[0], (Double) b[0]); }
            });
            for (Object[] o : near.subList(0, Math.min(60, near.size()))) {
                Line l = (Line) o[2];
                double at = (Double) o[1];
                Node n = new Node(l.x(at), l.y(at));
                join(new Edge(place, n, null, 0, 0), added);
                if (!on.containsKey(l)) {
                    on.put(l, new ArrayList<Tie>());
                }
                on.get(l).add(new Tie(at, n));
            }
        }
        for (Map.Entry<Line, List<Tie>> o : on.entrySet()) {
            Set<Edge> parts = new HashSet<Edge>();
            for (Tie t : o.getValue()) {
                parts.add(part(o.getKey(), t.at));
            }
            for (Edge e : parts) {                  // beside the edge itself, which stays
                List<Tie> ties = new ArrayList<Tie>();
                for (Tie t : o.getValue()) {
                    if (t.at >= e.from && t.at <= e.to) {
                        ties.add(t);
                    }
                }
                ties.add(new Tie(e.from, e.a));
                ties.add(new Tie(e.to, e.b));
                pieces(e.line, ties, added);
            }
        }
    }

    /** The edge that has a place on a line. */
    private Edge part(Line l, double at) {
        for (Edge e : tiles.get(key(l.left >> Ways.CELL + TILE, l.top >> Ways.CELL + TILE))) {
            if (e.line == l && at >= e.from && at <= e.to) {
                return e;
            }
        }
        throw new IllegalStateException();          // the edges of a line cover all of it
    }

    private static void join(Edge e, List<Edge> made) {
        e.a.edges.add(e);
        e.b.edges.add(e);
        made.add(e);
    }

    /** Makes edges of the pieces of a line between its ties. */
    private static void pieces(Line l, List<Tie> ties, List<Edge> made) {
        Collections.sort(ties, new Comparator<Tie>() {
            @Override public int compare(Tie a, Tie b) { return Float.compare(a.at, b.at); }
        });
        for (int i = 1; i < ties.size(); i++) {
            join(new Edge(ties.get(i - 1).node, ties.get(i).node, l, ties.get(i - 1).at, ties.get(i).at), made);
        }
    }

    /** Where a line is nearest to a place, and how far that is; null when it is farther than `most`. */
    private static double[] nearest(Line l, double px, double py, double most) {
        if (!l.near(px, py, most)) {
            return null;
        }
        double best = most * most, at = -1, x0 = l.x(0), y0 = l.y(0);
        for (int i = 0; i < l.last(); i++) {
            double x1 = l.x(i + 1), y1 = l.y(i + 1), vx = x1 - x0, vy = y1 - y0, wx = px - x0, wy = py - y0, n = vx * vx + vy * vy;
            double t = n > 0 ? Math.max(0, Math.min(1, (wx * vx + wy * vy) / n)) : 0, ex = t * vx - wx, ey = t * vy - wy, e = ex * ex + ey * ey;
            if (e < best) {
                best = e;
                at = i + t;
            }
            x0 = x1;
            y0 = y1;
        }
        return at < 0 ? null : new double[] {at, Math.sqrt(best)};
    }

    private static long key(int a, int b) {
        return (long) a << 32 | b & 0xFFFFFFFFL;
    }

    /** Reads the squares of the map that touch a rectangle, with a margin around it. */
    private void load(double left, double top, double right, double bottom, double margin) throws IOException {
        for (int tx = (int) (left - margin) >> Ways.CELL + TILE; tx <= (int) (right + margin) >> Ways.CELL + TILE; tx++) {
            for (int ty = (int) (top - margin) >> Ways.CELL + TILE; ty <= (int) (bottom + margin) >> Ways.CELL + TILE; ty++) {
                if (!tiles.containsKey(key(tx, ty))) {
                    tiles.put(key(tx, ty), tile(tx, ty));
                }
            }
        }
    }

    private List<Edge> tile(int tx, int ty) throws IOException {
        final double size = 1 << Ways.CELL + TILE, x0 = tx * size, y0 = ty * size;
        double metre = 40075016.7 / (1 << 25) * Math.cos(Math.toRadians(MapShop.lat(y0 + size / 2)));       // in a map unit
        // the lines, by cell: only those of one cell, or of the cells on both sides of its edge, can touch
        final int across = 1 << TILE;
        List<List<Line>> by = new ArrayList<List<Line>>();
        for (int i = 0; i < across * across; i++) {
            by.add(new ArrayList<Line>());
        }
        Set<Integer> maps = new HashSet<Integer>();
        for (Cells.Cell c : cells.in(0, x0 + 1, y0 + 1, x0 + size - 1, y0 + size - 1)) {
            if (c.kinds == null) {
                continue;
            }
            int cx = (int) Math.round(c.x) >> Ways.CELL, cy = (int) Math.round(c.y) >> Ways.CELL;
            List<Line> l = by.get((cy - (ty << TILE)) * across + cx - (tx << TILE));
            for (int i = 0; i < c.kinds.length; i++) {
                if (c.kinds[i] < FOOT || c.kinds[i] >= KINDS || c.kinds[i] == MOTORWAY) {
                    continue;
                }
                short[] p = c.points[i];
                int n = p.length / 2;
                Line line = new Line(p, cx << Ways.CELL, cy << Ways.CELL, c.map, c.kinds[i]);
                line.ties.add(new Tie(0, end(cx * 510 + p[0], cy * 510 + p[1], line.x(0), line.y(0))));
                line.ties.add(new Tie(n - 1, end(cx * 510 + p[2 * n - 2], cy * 510 + p[2 * n - 1], line.x(n - 1), line.y(n - 1))));
                l.add(line);
                maps.add(c.map);
            }
        }
        double touch = TOUCH / metre;
        double south = MapShop.lat(y0 + size + touch), north = MapShop.lat(y0 - touch), west = MapShop.lon(x0 - touch), east = MapShop.lon(x0 + size + touch);
        for (MapShop.Area a : shop.at(south, west, north, east)) {
            MapData d = shop.data(a);
            for (int i = d.firstFrom(south); i < d.lat.length && d.lat[i] <= north; i++) {
                if (d.lon[i] < west || d.lon[i] > east) {
                    continue;
                }
                long id = key(Float.floatToIntBits(d.lat[i]), Float.floatToIntBits(d.lon[i]));
                double jx = MapShop.x(d.lon[i]), jy = MapShop.y(d.lat[i]);
                Node node = junctions.get(id);
                if (node == null) {
                    junctions.put(id, node = new Node(jx, jy));
                }
                for (Line l : around(by, across, jx - x0, jy - y0, touch)) {
                    double[] p = nearest(l, jx, jy, touch);
                    if (p != null && !tied(l, node)) {
                        l.ties.add(new Tie(p[0], node));
                    }
                }
            }
        }
        if (maps.size() > 1) {                  // where one map ends, the way goes on in the other
            for (List<Line> cell : by) {
                for (Line l : cell) {
                    for (int e = 0; e < 2; e++) {
                        Node end = l.ties.get(e).node;
                        for (Line o : cell) {
                            double[] p = o.map == l.map ? null : nearest(o, end.x, end.y, touch);
                            if (p != null && !tied(o, end)) {
                                o.ties.add(new Tie(p[0], end));
                            }
                        }
                    }
                }
            }
        }
        List<Edge> made = new ArrayList<Edge>();
        for (List<Line> cell : by) {
            for (Line l : cell) {
                pieces(l, l.ties, made);
                l.ties = null;
            }
        }
        return made;
    }

    private static boolean tied(Line l, Node n) {
        for (Tie t : l.ties) {
            if (t.node == n) {
                return true;
            }
        }
        return false;
    }

    /** The lines of the cells within a distance of a place in a square. */
    private static List<Line> around(List<List<Line>> by, int across, double x, double y, double far) {
        int cell = 1 << Ways.CELL, left = Math.max(0, (int) Math.floor((x - far) / cell)), right = Math.min(across - 1, (int) Math.floor((x + far) / cell));
        int top = Math.max(0, (int) Math.floor((y - far) / cell)), bottom = Math.min(across - 1, (int) Math.floor((y + far) / cell));
        if (left == right && top == bottom) {
            return by.get(top * across + left);
        }
        List<Line> l = new ArrayList<Line>();
        for (int cy = top; cy <= bottom; cy++) {
            for (int cx = left; cx <= right; cx++) {
                l.addAll(by.get(cy * across + cx));
            }
        }
        return l;
    }

    /** The place where a line ends, the same one for all lines that end there. */
    private Node end(int gx, int gy, double x, double y) {
        Node n = ends.get(key(gx, gy));
        if (n == null) {
            ends.put(key(gx, gy), n = new Node(x, y));
        }
        return n;
    }
}
