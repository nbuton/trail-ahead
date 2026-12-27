package fr.nicolas.gpxwatch;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Downloads maps to the phone, one country after the other, also while the app is closed or the screen is off. */
public class DownloadService extends Service {
    /** Instead of a country: takes the maps of France over from the separate maps app. */
    static final String ADOPT = "adopt";
    private static final int[] PAUSES = {3, 10, 20, 40, 60, 60};     // seconds, when the internet is gone; then it gives up

    private static final List<String> queue = new ArrayList<String>();       // the first one is on its way
    private static volatile boolean stop;
    static volatile int percent;
    static volatile boolean waiting;            // for the internet
    static volatile int problem;                // what went wrong last, as a text, or 0

    private Thread worker;

    static void start(Context c, String code) {
        synchronized (queue) {
            if (queue.contains(code)) {
                return;
            }
        }
        problem = 0;
        c.startForegroundService(new Intent(c, DownloadService.class).putExtra("code", code));
    }

    /** What is being downloaded or waits for its turn. */
    static List<String> all() {
        synchronized (queue) {
            return new ArrayList<String>(queue);
        }
    }

    static String current() {
        synchronized (queue) {
            return queue.isEmpty() ? null : queue.get(0);
        }
    }

    static void cancel(String code) {
        synchronized (queue) {
            if (code.equals(current())) {
                stop = true;
                queue.notifyAll();
            } else {
                queue.remove(code);
            }
        }
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager m = getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel("maps", getString(R.string.phonemaps), NotificationManager.IMPORTANCE_LOW));
        startForeground(2, notice(getString(R.string.phonemaps), 0, true));
        String code = intent == null ? null : intent.getStringExtra("code");
        synchronized (queue) {
            if (code != null && !queue.contains(code)) {
                queue.add(code);
            }
            if (queue.isEmpty()) {
                stopSelf();
            } else if (worker == null) {
                worker = new Thread(this::work, "maps");
                worker.start();
            }
        }
        return START_REDELIVER_INTENT;          // goes on by itself when Android needed the memory
    }

    private Notification notice(String title, int percent, boolean going) {
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, PhoneMapsActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, "maps").setSmallIcon(R.drawable.ic_download).setContentTitle(title).setContentIntent(open)
                .setOngoing(going).setAutoCancel(!going).setOnlyAlertOnce(true);
        return (going ? b.setProgress(100, percent, false) : b).build();
    }

    private void work() {
        NotificationManager m = getSystemService(NotificationManager.class);
        PowerManager.WakeLock awake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gpxwatch:maps");
        awake.acquire();
        try {
            while (true) {
                String code;
                synchronized (queue) {
                    if (queue.isEmpty()) {
                        worker = null;
                        stopSelf();
                        return;
                    }
                    code = queue.get(0);
                }
                stop = false;
                percent = 0;
                String name = PhoneMapsActivity.name(this, code);
                m.notify(2, notice(name, 0, true));
                boolean ok = false;
                try {
                    ok = fetch(code, name, m);
                } catch (Countries.NoRoom e) {
                    problem = R.string.nospace;
                } catch (IOException e) {
                    Log.w("gpxwatch", e);
                    problem = code.equals(ADOPT) ? R.string.notadopted : R.string.broken;
                } catch (RuntimeException e) {
                    Log.w("gpxwatch", e);
                    problem = R.string.broken;
                }
                waiting = false;
                MapShop.get(this).reload();
                synchronized (queue) {
                    queue.remove(code);
                }
                if (ok) {
                    m.notify(3, notice(getString(R.string.arrived, name), 100, false));
                } else if (problem != 0) {
                    m.notify(3, notice(getString(problem), 0, false));
                }
            }
        } finally {
            awake.release();
            synchronized (queue) {
                if (worker == Thread.currentThread()) {     // it broke down: nothing may seem to be on its way for ever
                    worker = null;
                    queue.clear();
                }
            }
        }
    }

    /** Returns false when it was stopped. */
    private boolean fetch(String code, final String name, final NotificationManager m) throws IOException {
        if (code.equals(ADOPT)) {
            return Countries.adopt(this, MapShop.old(this), p -> at((int) p, name, m));
        }
        Countries.Country country = null;
        for (Countries.Country n : Countries.known(this)) {
            if (n.code.equals(code)) {
                country = n;
            }
        }
        if (country == null) {
            throw new IOException("unknown: " + code);
        }
        final long size = Math.max(1, country.bytes);
        final long[] reached = {0};
        long before = 0;
        for (int tries = 0; ; tries++) {
            try {
                return Countries.download(this, country, bytes -> {
                    reached[0] = bytes;
                    waiting = false;
                    return at((int) (100 * bytes / size), name, m);
                });
            } catch (Countries.NoRoom e) {
                throw e;
            } catch (IOException e) {
                Log.w("gpxwatch", e);
                if (reached[0] > before) {
                    before = reached[0];
                    tries = 0;                  // it does get on
                }
                if (tries == PAUSES.length) {
                    throw e;
                }
                waiting = true;
                synchronized (queue) {
                    try {
                        if (!stop) {
                            queue.wait(PAUSES[tries] * 1000L);
                        }
                    } catch (InterruptedException x) {
                        return false;
                    }
                }
                if (stop) {
                    return false;
                }
            }
        }
    }

    private boolean at(int now, String name, NotificationManager m) {
        if (now != percent) {
            percent = now;
            m.notify(2, notice(name + " · " + now + " %", now, true));
        }
        return !stop;
    }
}
