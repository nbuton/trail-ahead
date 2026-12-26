package fr.nicolas.gpxwatch;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Finds the places along a route where the runner could take a wrong path, and describes them for the watch.
 *
 * fork: u16 distance from the start (in the distance unit of the route), i8 x, i8 y of the fork from the route there (metres,
 * x to the east, y to the south), u8 number of ways to choose from << 4 | which of them is right, counted from the left (0 of 0
 * for a plain turn), u8 number n of wrong ways, then the right way and the n wrong ones: i8 angle in the drawing (2 degrees,
 * right is positive, 0 is straight on), and four points on it 12, 25, 45 and 80 m further, i8 x and i8 y in metres from the fork.
 * In the drawing the angles are spread, so that nearly parallel paths can be told apart.
 *
 * The map does not know every path in a forest. So the clear bends of the route itself are told too, as a fork with no way but the
 * right one: what lies there may be a junction. The watch shows those without vibrating.
 */
final class Forks {
    static final int[] AT = {12, 25, 45, 80};
    private static final double NEAR = 60;      // degrees between ways that can be mistaken for each other
    private static final double TURN = 35;      // a change of direction that needs telling, even without another way ahead
    private static final double SPREAD = 32;    // least angle between two ways in the drawing
    private static final double BEND = 50;      // a change of direction within 20 m that is told where the map has no junction
    private static final int MOST = 700;

    static final class Branch {
        final double[] x = new double[AT.length], y = new double[AT.length];    // metres from the fork, y to the south
        double angle;                           // from straight on, right is positive
        double drawn;
    }

    static final class Fork {
        double at;                              // metres from the start
        double x, y;                            // from the route there
        int options, choice;
        Branch right;
        final List<Branch> wrong = new ArrayList<Branch>();
    }

    private final double[] d, x, y;             // the route: metres from the start, map units
    private final double m;                     // metres per map unit
    private final Ways ways;

    private Forks(double[] d, double[] x, double[] y, double m, Ways ways) {
        this.d = d;
        this.x = x;
        this.y = y;
        this.m = m;
        this.ways = ways;
    }

    /** junctions holds the map units x, y of the junctions around the route. */
    static List<Fork> find(double[] d, double[] x, double[] y, double m, Ways ways, List<double[]> junctions) {
        return new Forks(d, x, y, m, ways).find(junctions);
    }

    private List<Fork> find(List<double[]> junctions) {
        List<Fork> all = new ArrayList<Fork>();
        for (double[] j : junctions) {
            List<Branch> arms = arms(j[0], j[1]);
            if (arms.size() < 3) {
                continue;
            }
            for (double at : passes(j[0], j[1])) {
                Fork f = fork(at, j, arms);
                if (f != null) {
                    all.add(f);
                }
            }
        }
        Collections.sort(all, new Comparator<Fork>() {
            @Override public int compare(Fork a, Fork b) { return Double.compare(a.at, b.at); }
        });
        // junctions a few steps apart are one place for the runner: keep the one with the most ways to choose from
        List<Fork> out = new ArrayList<Fork>();
        for (Fork f : all) {
            Fork last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (last == null || f.at - last.at > 9) {
                out.add(f);
            } else if (f.options > last.options || f.options == last.options && Math.abs(f.right.angle) > Math.abs(last.right.angle)) {
                out.set(out.size() - 1, f);
            }
        }
        bends(out);
        // a route through many streets: bends and plain turns give way first
        for (int i = out.size() - 1; i >= 0 && out.size() > MOST; i--) {
            if (out.get(i).wrong.isEmpty()) {
                out.remove(i);
            }
        }
        for (int most = 2; out.size() > MOST && most <= 3; most++) {
            for (int i = out.size() - 1; i >= 0 && out.size() > MOST; i--) {
                if (out.get(i).options < most) {
                    out.remove(i);
                }
            }
        }
        return out;
    }

    /** Adds the bends of the route that are not at one of the forks. */
    private void bends(List<Fork> forks) {
        List<Fork> found = new ArrayList<Fork>();
        double end = d[d.length - 1];
        Fork open = null;                       // the sharpest place of the bend that is being passed
        for (double s = 20; s < end - 20; s += 4) {
            double a = bend(s);
            if (open != null && s - open.at > 24) {
                found.add(open);
                open = null;
            }
            if (Math.abs(a) >= BEND && (open == null || Math.abs(a) > Math.abs(open.right.angle))) {
                open = new Fork();
                open.at = s;
                open.right = new Branch();
                open.right.angle = open.right.drawn = Math.max(-145, Math.min(145, a));
                for (int i = 0; i < AT.length; i++) {
                    double to = Math.min(end, s + AT[i]);
                    open.right.x[i] = (Route.interp(to, d, x) - Route.interp(s, d, x)) * m;
                    open.right.y[i] = (Route.interp(to, d, y) - Route.interp(s, d, y)) * m;
                }
            }
        }
        if (open != null) {
            found.add(open);
        }
        int k = 0, known = forks.size();
        for (Fork f : found) {
            while (k < known && forks.get(k).at < f.at - 25) {
                k++;
            }
            if (k == known || forks.get(k).at > f.at + 25) {
                forks.add(f);
            }
        }
        Collections.sort(forks, new Comparator<Fork>() {
            @Override public int compare(Fork a, Fork b) { return Double.compare(a.at, b.at); }
        });
    }

    /** The change of direction at a distance, from 20 m before to 20 m after; 0 where the runner of a recorded route stood still. */
    private double bend(double s) {
        double px = Route.interp(s, d, x), py = Route.interp(s, d, y);
        double ax = px - Route.interp(s - 20, d, x), ay = py - Route.interp(s - 20, d, y);
        double bx = Route.interp(s + 20, d, x) - px, by = Route.interp(s + 20, d, y) - py;
        if (Math.hypot(ax, ay) * m < 15 || Math.hypot(bx, by) * m < 15) {
            return 0;
        }
        return Math.toDegrees(Math.atan2(ax * by - ay * bx, ax * bx + ay * by));
    }

    /** Distances at which the route comes within 15 m of a junction, once for every pass. */
    private List<Double> passes(double jx, double jy) {
        List<Double> l = new ArrayList<Double>();
        double limit = 15 / m, best = limit, at = -1;
        for (int i = 0; i + 1 < x.length; i++) {
            double vx = x[i + 1] - x[i], vy = y[i + 1] - y[i], n = vx * vx + vy * vy;
            double t = n > 0 ? Math.max(0, Math.min(1, ((jx - x[i]) * vx + (jy - y[i]) * vy) / n)) : 0;
            double e = Math.hypot(x[i] + t * vx - jx, y[i] + t * vy - jy), s = d[i] + t * (d[i + 1] - d[i]);
            if (at >= 0 && s - at > 60) {
                l.add(at);
                at = -1;
                best = limit;
            }
            if (e < best) {
                best = e;
                at = s;
            }
        }
        if (at >= 0) {
            l.add(at);
        }
        return l;
    }

    /** The ways that leave a junction, each followed for 80 m. */
    private List<Branch> arms(double jx, double jy) {
        List<Ways.Way> around = ways.near(jx, jy, 90 / m);
        List<Branch> l = new ArrayList<Branch>();
        for (Ways.Way w : around) {
            // the nearest place on the way; the simplified lines miss the junction by a metre or two
            double best = 3.5 / m, part = 0;
            int at = -1;
            for (int i = 0; i + 1 < w.x.length; i++) {
                double vx = w.x[i + 1] - w.x[i], vy = w.y[i + 1] - w.y[i], n = vx * vx + vy * vy;
                double t = n > 0 ? Math.max(0, Math.min(1, ((jx - w.x[i]) * vx + (jy - w.y[i]) * vy) / n)) : 0;
                double e = Math.hypot(w.x[i] + t * vx - jx, w.y[i] + t * vy - jy);
                if (e < best) {
                    best = e;
                    at = i;
                    part = t;
                }
            }
            if (at < 0) {
                continue;
            }
            double px = w.x[at] + part * (w.x[at + 1] - w.x[at]), py = w.y[at] + part * (w.y[at + 1] - w.y[at]);
            for (int dir = -1; dir <= 1; dir += 2) {
                Branch b = follow(around, w, dir > 0 ? at + 1 : at, dir, px, py, jx, jy);
                if (b == null) {
                    continue;
                }
                boolean same = false;
                for (Branch o : l) {
                    same |= Math.hypot(o.x[1] - b.x[1], o.y[1] - b.y[1]) < 2.5 && Math.hypot(o.x[2] - b.x[2], o.y[2] - b.y[2]) < 4;
                }
                if (!same) {
                    l.add(b);
                }
            }
        }
        return l;
    }

    /** Follows a way from px, py, and where it ends the one that goes straightest on. Null when it is shorter than 8 m. */
    private Branch follow(List<Ways.Way> around, Ways.Way w, int i, int dir, double px, double py, double jx, double jy) {
        Branch b = new Branch();
        double gone = 0, hx = 0, hy = 0;
        int k = 0;
        for (int hops = 0; hops < 12; hops++) {
            for (; i >= 0 && i < w.x.length; i += dir) {
                double sx = w.x[i] - px, sy = w.y[i] - py, s = Math.hypot(sx, sy) * m;
                if (s < 1e-6) {
                    continue;
                }
                while (k < AT.length && gone + s >= AT[k]) {
                    double t = (AT[k] - gone) / s;
                    b.x[k] = (px + t * sx - jx) * m;
                    b.y[k++] = (py + t * sy - jy) * m;
                }
                if (k == AT.length) {
                    return b;
                }
                gone += s;
                hx = sx / s;
                hy = sy / s;
                px = w.x[i];
                py = w.y[i];
            }
            Ways.Way next = null;
            double best = .5 / m;           // never turns back
            int from = 0, way = 1;
            for (Ways.Way o : around) {
                if (o == w) {
                    continue;
                }
                for (int e = 0; e < 2; e++) {
                    int a = e == 0 ? 0 : o.x.length - 1, z = e == 0 ? 1 : -1;
                    if (Math.hypot(o.x[a] - px, o.y[a] - py) * m > 2.5) {
                        continue;
                    }
                    double vx = o.x[a + z] - o.x[a], vy = o.y[a + z] - o.y[a], n = Math.hypot(vx, vy);
                    double c = n > 0 ? (vx * hx + vy * hy) / n : -1;
                    if (c > best) {
                        best = c;
                        next = o;
                        from = a + z;
                        way = z;
                    }
                }
            }
            if (next == null) {
                break;
            }
            w = next;
            i = from;
            dir = way;
        }
        if (gone < 8) {
            return null;
        }
        for (; k < AT.length; k++) {        // it ends here: go straight on in the description
            b.x[k] = (px - jx) * m + hx * m * (AT[k] - gone);
            b.y[k] = (py - jy) * m + hy * m * (AT[k] - gone);
        }
        return b;
    }

    private Fork fork(double at, double[] j, List<Branch> arms) {
        double end = d[d.length - 1];
        if (at < 10 || end - at < 15) {
            return null;
        }
        Fork f = new Fork();
        f.at = at;
        f.x = (j[0] - Route.interp(at, d, x)) * m;
        f.y = (j[1] - Route.interp(at, d, y)) * m;
        Branch out = nearest(arms, at, 1, j, null), in = nearest(arms, at, -1, j, out);
        if (out == null) {                  // the route leaves the mapped paths here
            out = new Branch();
            for (int i = 0; i < AT.length; i++) {
                out.x[i] = (Route.interp(Math.min(end, at + AT[i]), d, x) - j[0]) * m;
                out.y[i] = (Route.interp(Math.min(end, at + AT[i]), d, y) - j[1]) * m;
            }
        }
        // the direction of arrival: along the mapped path if it is known
        double ax, ay;
        if (in != null) {
            ax = -in.x[1];
            ay = -in.y[1];
        } else {
            ax = (j[0] - Route.interp(at - 25, d, x)) * m;
            ay = (j[1] - Route.interp(at - 25, d, y)) * m;
        }
        f.right = out;
        turn(out, ax, ay);
        boolean straighter = false;
        List<Branch> ahead = new ArrayList<Branch>();
        ahead.add(out);
        for (Branch b : arms) {
            if (b == in || b == out) {
                continue;
            }
            turn(b, ax, ay);
            f.wrong.add(b);
            straighter |= Math.abs(b.angle) < Math.abs(out.angle);
            if (Math.abs(b.angle - out.angle) <= NEAR && Math.abs(b.angle) < 150) {
                ahead.add(b);
            }
        }
        if (f.wrong.isEmpty() || ahead.size() == 1 && Math.abs(out.angle) < TURN && !(straighter && Math.abs(out.angle) > 20)) {
            return null;                    // the runner simply goes on
        }
        Comparator<Branch> order = new Comparator<Branch>() {
            @Override public int compare(Branch a, Branch b) { return Double.compare(a.angle, b.angle); }
        };
        if (ahead.size() > 1) {
            Collections.sort(ahead, order);
            f.options = Math.min(15, ahead.size());
            f.choice = Math.min(15, ahead.indexOf(out) + 1);
        }
        for (int i = f.wrong.size() - 1; i >= 0; i--) {
            if (Math.abs(f.wrong.get(i).angle) > 135) {
                f.wrong.remove(i);          // nobody takes a path that leads back by mistake
            }
        }
        while (f.wrong.size() > 6) {
            f.wrong.remove(f.wrong.size() - 1);
        }
        List<Branch> all = new ArrayList<Branch>(f.wrong);
        all.add(out);
        Collections.sort(all, order);
        spread(all);
        return f;
    }

    /** The arm that the route follows, forwards or backwards; null when none is close. */
    private Branch nearest(List<Branch> arms, double at, int dir, double[] j, Branch not) {
        Branch best = null;
        double least = 15;
        for (Branch b : arms) {
            if (b == not) {
                continue;
            }
            // from the points of the arm to the route: a recorded route has detours and jumps, so its own distances don't help
            double sum = 0, weight = 0;
            for (int i = 0; i < 3; i++) {
                if (dir > 0 ? at + AT[i] > d[d.length - 1] : at < AT[i]) {
                    break;
                }
                sum += (i + 1) * toRoute(j[0] + b.x[i] / m, j[1] + b.y[i] / m, dir > 0 ? at : at - 2 * AT[i] - 20, dir > 0 ? at + 2 * AT[i] + 20 : at);
                weight += i + 1;
            }
            if (weight > 0 && sum / weight < least) {
                least = sum / weight;
                best = b;
            }
        }
        return best;
    }

    /** Metres from a place to the part of the route between two distances. */
    private double toRoute(double px, double py, double from, double to) {
        int i = java.util.Arrays.binarySearch(d, from);
        double best = 1e9;
        for (i = Math.max(0, i < 0 ? -i - 2 : i); i + 1 < d.length && d[i] < to; i++) {
            double vx = x[i + 1] - x[i], vy = y[i + 1] - y[i], n = d[i + 1] - d[i];
            double least = Math.max(0, (from - d[i]) / n), most = Math.min(1, (to - d[i]) / n);
            double t = Math.max(least, Math.min(most, ((px - x[i]) * vx + (py - y[i]) * vy) / Math.max(1e-9, vx * vx + vy * vy)));
            best = Math.min(best, Math.hypot(x[i] + t * vx - px, y[i] + t * vy - py) * m);
        }
        return best;
    }

    private static void turn(Branch b, double ax, double ay) {
        double bx = b.x[1], by = b.y[1];
        b.angle = Math.toDegrees(Math.atan2(ax * by - ay * bx, ax * bx + ay * by));
    }

    /** Moves the drawn angles apart, keeping their order and their middle. */
    private static void spread(List<Branch> l) {
        for (Branch b : l) {
            b.drawn = b.angle;
        }
        for (int round = 0; round < 60; round++) {
            for (int i = 0; i + 1 < l.size(); i++) {
                double lack = Math.min(SPREAD, 280.0 / l.size()) - (l.get(i + 1).drawn - l.get(i).drawn);
                if (lack > 0) {
                    l.get(i).drawn -= lack / 2;
                    l.get(i + 1).drawn += lack / 2;
                }
            }
            for (Branch b : l) {            // and away from the path that the runner comes from
                b.drawn = Math.max(-145, Math.min(145, b.drawn));
            }
        }
    }

    static byte[] pack(List<Fork> forks, int unit) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (Fork f : forks) {
            int at = (int) (f.at / unit);
            o.write(at);
            o.write(at >> 8);
            o.write(small(f.x));
            o.write(small(f.y));
            o.write(f.options << 4 | f.choice);
            o.write(f.wrong.size());
            pack(o, f.right);
            for (Branch b : f.wrong) {
                pack(o, b);
            }
        }
        return o.toByteArray();
    }

    private static void pack(ByteArrayOutputStream o, Branch b) {
        o.write(small(b.drawn / 2));
        for (int i = 0; i < AT.length; i++) {
            o.write(small(b.x[i]));
            o.write(small(b.y[i]));
        }
    }

    private static int small(double v) {
        return (int) Math.max(-127, Math.min(127, Math.rint(v)));
    }
}
