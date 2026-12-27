package fr.nicolas.gpxwatch;

/** The points of a saved route: places in map units (see Ways.java), distances and heights in metres. */
final class Track {
    private static final int EITHER_SIDE = 100;     // metres over which a gradient is measured, before and after a place
    final double[] x, y, at, height;
    final double left, top, right, bottom, length, low, high;

    Track(Library.Entry e) {
        this(e.points, e.about.optInt("s", 1), e.about.optInt("u", 1), e.about.optInt("x0"), e.about.optInt("y0"));
    }

    Track(Route r) {
        this(r.points, r.scale, r.unit, r.x0, r.y0);
    }

    private Track(byte[] b, int scale, int unit, int x0, int y0) {
        int n = b.length / Route.POINT;
        x = new double[n];
        y = new double[n];
        at = new double[n];
        height = new double[n];
        double l = 1e12, t = 1e12, r = -1e12, d = -1e12, min = 1e12, max = -1e12;
        for (int i = 0; i < n; i++) {
            x[i] = x0 + (double) scale * value(b, i, 0);
            y[i] = y0 + (double) scale * value(b, i, 2);
            at[i] = (double) unit * value(b, i, 4);
            height[i] = (short) value(b, i, 6);
            l = Math.min(l, x[i]);
            r = Math.max(r, x[i]);
            t = Math.min(t, y[i]);
            d = Math.max(d, y[i]);
            min = Math.min(min, height[i]);
            max = Math.max(max, height[i]);
        }
        left = l;
        top = t;
        right = r;
        bottom = d;
        low = min;
        high = max;
        length = at[n - 1];
    }

    private static int value(byte[] b, int i, int from) {
        return b[i * Route.POINT + from] & 255 | (b[i * Route.POINT + from + 1] & 255) << 8;
    }

    double xAt(double metres) {
        return Route.interp(metres, at, x);
    }

    double yAt(double metres) {
        return Route.interp(metres, at, y);
    }

    double heightAt(double metres) {
        return Route.interp(metres, at, height);
    }

    /** Average gradient around a place, in percent. */
    double gradeAt(double metres) {
        double a = Math.max(0, metres - EITHER_SIDE), b = Math.min(length, metres + EITHER_SIDE);
        return b - a < 1 ? 0 : 100 * (heightAt(b) - heightAt(a)) / (b - a);
    }

    /** The colour of a gradient, the same as on the watch. */
    static int color(double grade) {
        return grade < 3 ? 0xFF4CAF50 : grade < 6 ? 0xFFE8C020 : grade < 10 ? 0xFFFF8C1A : grade < 15 ? 0xFFE53935 : 0xFF8E24AA;
    }
}
