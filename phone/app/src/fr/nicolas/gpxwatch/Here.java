package fr.nicolas.gpxwatch;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.util.List;

/** Finds out where the phone is, for one screen. */
final class Here {
    private static final int LOCATE = 1;            // the number of the question for the permission
    private static final int PATIENCE = 20000;      // ms

    interface Found {
        /** Not called when the screen is gone; null when the position is not to be had. */
        void at(Location l);
    }

    private final Activity activity;
    private Found waiting;                          // for the permission
    private int age;
    private int number;                             // of the last search; the answers to older ones don't count

    Here(Activity activity) {
        this.activity = activity;
    }

    private boolean may(String permission) {
        return activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    /** Asks for the permission if necessary. A position known already will do when it is not older than so many minutes. */
    void find(int minutes, Found found) {
        age = minutes;
        if (may(Manifest.permission.ACCESS_FINE_LOCATION) || may(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            look(found);
        } else {
            waiting = found;
            activity.requestPermissions(new String[] {Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATE);
        }
    }

    /** For Activity.onRequestPermissionsResult. */
    void answered(int request) {
        if (request == LOCATE && waiting != null) {
            Found f = waiting;
            waiting = null;
            if (may(Manifest.permission.ACCESS_FINE_LOCATION) || may(Manifest.permission.ACCESS_COARSE_LOCATION)) {
                look(f);
            } else {
                f.at(null);
            }
        }
    }

    private void look(final Found found) {
        final LocationManager m = (LocationManager) activity.getSystemService(Context.LOCATION_SERVICE);
        Location best = null;
        for (String p : m.getProviders(true)) {
            Location l = m.getLastKnownLocation(p);
            if (l != null && (best == null || l.getTime() > best.getTime())) {
                best = l;
            }
        }
        if (best != null && System.currentTimeMillis() - best.getTime() < age * 60000L) {
            found.at(best);
            return;
        }
        List<String> on = m.getProviders(true);
        String provider = on.contains(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER
                : may(Manifest.permission.ACCESS_FINE_LOCATION) && on.contains(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null;
        if (provider == null) {
            found.at(null);
            return;
        }
        final int mine = ++number;
        final LocationListener listener = new LocationListener() {
            @Override public void onLocationChanged(Location l) {
                m.removeUpdates(this);
                if (mine == number && !activity.isDestroyed()) {
                    number++;
                    found.at(l);
                }
            }
            @Override public void onProviderEnabled(String p) { }
            @Override public void onProviderDisabled(String p) { }
            @Override public void onStatusChanged(String p, int status, Bundle extras) { }
        };
        m.requestLocationUpdates(provider, 0, 0, listener, Looper.getMainLooper());
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            m.removeUpdates(listener);
            if (mine == number && !activity.isDestroyed()) {
                number++;
                found.at(null);
            }
        }, PATIENCE);
    }
}
