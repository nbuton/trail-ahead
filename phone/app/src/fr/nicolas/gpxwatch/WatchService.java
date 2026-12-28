package fr.nicolas.gpxwatch;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.IBinder;
import android.util.Log;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * Answers the watch while a route is waiting. The watch asks through Garmin Connect, which runs on this phone too,
 * so the server only listens to the phone itself.
 */
public class WatchService extends Service {
    static final int PORT = 22223;
    private static final int LINGER_MS = 5 * 60 * 1000;     // so that "Checking" on the watch still gets an answer
    private static final String QUIET = "quiet";
    static volatile boolean portTaken;

    private ServerSocket socket;

    static void start(Context c) {
        c.startForegroundService(new Intent(c, WatchService.class));
    }

    /** While the app is on the screen it also listens when nothing waits, without a notification: the watch may tell which maps it has.
     *  Android stops this soon after the app is left. */
    static void listen(Context c) {
        try {
            c.startService(new Intent(c, WatchService.class).putExtra(QUIET, true));
        } catch (IllegalStateException e) {
            Log.w("gpxwatch", e);       // the app has just left the screen
        }
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        boolean quiet = intent != null && intent.getBooleanExtra(QUIET, false);
        if (!quiet) {
            show();
        }
        open();
        return quiet ? START_NOT_STICKY : START_STICKY;
    }

    private void show() {
        NotificationManager m = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        m.createNotificationChannel(new NotificationChannel("watch", getString(R.string.channel), NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "watch").setSmallIcon(R.drawable.ic_watch).setContentTitle(getString(R.string.waiting))
                .setContentText(getString(R.string.notice)).setContentIntent(open).setOngoing(true).build());
    }

    private void open() {
        if (socket == null) {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), PORT));
                s.setSoTimeout(10000);
                socket = s;
                portTaken = false;
                new Thread(new Runnable() {
                    @Override public void run() { serve(); }
                }, "watch").start();
            } catch (IOException e) {
                Log.w("gpxwatch", e);
                portTaken = true;
                stopSelf();
            }
        }
    }

    private void serve() {
        Library library = Library.get(this);
        MapShop shop = MapShop.get(this);
        ServerSocket s = socket;
        long busy = System.currentTimeMillis();
        while (!s.isClosed()) {
            if (library.pending() || shop.pending()) {
                busy = System.currentTimeMillis();
            } else if (System.currentTimeMillis() - busy > LINGER_MS) {
                stopSelf();
                return;
            }
            try {
                Socket c = s.accept();
                try {
                    c.setSoTimeout(5000);
                    answer(c, library, shop);
                } finally {
                    c.close();
                }
            } catch (IOException e) {
                // nobody asked for a while, or the connection broke: the watch asks again
            }
        }
    }

    static void answer(Socket c, Library library, MapShop shop) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), "ISO-8859-1"));
        String request = in.readLine();
        for (String line = in.readLine(); line != null && line.length() > 0; line = in.readLine()) {
            // headers are not needed
        }
        String[] words = request == null ? new String[0] : request.split(" ");
        String answer = null;
        if (words.length > 1 && (words[0].equals("GET") || words[0].equals("HEAD"))) {
            Uri u = Uri.parse("http://localhost" + words[1]);
            answer = "/fixed".equals(u.getPath()) ? shop.fixed(number(u.getQueryParameter("i")), number(u.getQueryParameter("n")), u.getQueryParameter("names")) : library.answer(u.getPath(), number(u.getQueryParameter("id")), number(u.getQueryParameter("i")),
                    number(u.getQueryParameter("half")), u.getQueryParameter("maps"), u.getQueryParameter("app"), u.getQueryParameter("f") != null, shop);
        }
        byte[] body = (answer == null ? "{\"error\":true}" : answer).getBytes("UTF-8");
        OutputStream out = c.getOutputStream();
        out.write(("HTTP/1.1 " + (answer == null ? "404 Not Found" : "200 OK") + "\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: "
                + body.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes("ISO-8859-1"));
        if (words.length == 0 || !words[0].equals("HEAD")) {
            out.write(body);
        }
        out.flush();
    }

    private static int number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override public void onDestroy() {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException e) {
                Log.w("gpxwatch", e);
            }
            socket = null;
        }
    }
}
