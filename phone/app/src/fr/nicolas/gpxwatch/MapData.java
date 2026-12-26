package fr.nicolas.gpxwatch;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Path junctions and coarse heights of the installed map, written by tools/pack.py --out. */
final class MapData {
    final float[] lon, lat;             // junctions, sorted by latitude
    private final int rows, columns;
    private final double x0, y0, dx, dy;
    private final short[] heights;

    MapData(InputStream in) throws IOException {
        DataInputStream d = new DataInputStream(new BufferedInputStream(in, 1 << 16));
        try {
            int n = d.readInt();
            rows = d.readInt();
            columns = d.readInt();
            x0 = d.readDouble();
            y0 = d.readDouble();
            dx = d.readDouble();
            dy = d.readDouble();
            lon = new float[n];
            lat = new float[n];
            for (int i = 0; i < n; i++) {
                lon[i] = d.readFloat();
                lat[i] = d.readFloat();
            }
            heights = new short[rows * columns];
            for (int i = 0; i < heights.length; i++) {
                heights[i] = d.readShort();
            }
        } finally {
            d.close();
        }
    }

    /** Height in metres, or NaN outside the map. */
    double height(double la, double lo) {
        int i = (int) Math.rint((la - y0) / dy), j = (int) Math.rint((lo - x0) / dx);
        return i < 0 || j < 0 || i >= rows || j >= columns ? Double.NaN : heights[i * columns + j];
    }

    /** True when there is a junction within the distance in metres. */
    boolean junctionNear(double la, double lo, double metres) {
        double d = metres / 111320, q = Math.cos(Math.toRadians(la));
        for (int i = firstFrom(la - d); i < lat.length && lat[i] <= la + d; i++) {
            double u = (lon[i] - lo) * q, v = lat[i] - la;
            if (u * u + v * v < d * d) {
                return true;
            }
        }
        return false;
    }

    /** True inside the map: there are junctions within 3 km. */
    boolean covers(double la, double lo) {
        return !Double.isNaN(height(la, lo)) && junctionNear(la, lo, 3000);
    }

    private int firstFrom(double la) {
        int a = 0, b = lat.length;
        while (a < b) {
            int m = (a + b) >>> 1;
            if (lat[m] < la) { a = m + 1; } else { b = m; }
        }
        return a;
    }
}
