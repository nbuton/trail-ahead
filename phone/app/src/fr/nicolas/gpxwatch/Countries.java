package fr.nicolas.gpxwatch;

import android.content.Context;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Maps on the phone: France and other countries, each downloaded once, when asked for. A country is a folder with its maps and list.json. */
final class Countries {
    /** The address that holds countries.json and a folder for each country (tools/countries.py of the watch app). */
    static String home = "https://raw.githubusercontent.com/nbuton/garmin-maps/main/";
    static final String BORDERS = "XB";         // the "country" with the strips along the French border
    private static final String INDEX = "countries.json", LIST = "list.json", PACKED = ".z";
    private static final int WAIT = 20000;

    static final class Country {
        String code, name;
        long bytes;
        boolean here;               // on the phone
        final List<String> files = new ArrayList<String>();
        final List<Long> sizes = new ArrayList<Long>();
        private final List<Long> sums = new ArrayList<Long>();      // checksums
    }

    interface Progress {
        /** Returns false to stop. */
        boolean at(long bytes);
    }

    static final class NoRoom extends IOException {
        NoRoom() {
            super("no room on the phone");
        }
    }

    private static File root(Context c) {
        File f = new File(c.getFilesDir(), "countries");
        f.mkdirs();
        return f;
    }

    /** The countries that are complete. */
    static List<File> folders(Context c) {
        List<File> l = new ArrayList<File>();
        File[] all = root(c).listFiles();
        for (File f : all == null ? new File[0] : all) {
            if (new File(f, LIST).exists()) {
                l.add(f);
            }
        }
        return l;
    }

    static boolean here(Context c, String code) {
        return new File(new File(root(c), code), LIST).exists();
    }

    /** One of the files of a country, unpacked, or null when it has none of that name. */
    static InputStream file(File country, String name) throws IOException {
        File f = new File(country, name), packed = new File(country, name + PACKED);
        if (f.exists()) {
            return new FileInputStream(f);
        }
        // the unpacker wants one more byte after the end
        return !packed.exists() ? null : new InflaterInputStream(new SequenceInputStream(new FileInputStream(packed), new ByteArrayInputStream(new byte[1])),
                new Inflater(true), 1 << 15) {
            @Override public void close() throws IOException {
                super.close();
                inf.end();
            }
        };
    }

    /** The countries as they were the last time that the list was read; none before the first. */
    static List<Country> known(Context c) throws IOException {
        File f = new File(root(c), INDEX);
        try {
            return f.exists() ? countries(text(new FileInputStream(f)), c) : new ArrayList<Country>();
        } catch (JSONException e) {
            f.delete();                         // from an older version of this app: it is read again
            return new ArrayList<Country>();
        }
    }

    /** Reads the list of the countries again. Needs the internet. */
    static void refresh(Context c) throws IOException {
        String s = text(open(home + INDEX, 0).getInputStream());
        try {
            countries(s, c);                    // nothing that can't be read is kept
        } catch (JSONException e) {
            throw new IOException(e);
        }
        File part = new File(root(c), INDEX + ".part");
        FileOutputStream out = new FileOutputStream(part);
        try {
            out.write(s.getBytes("UTF-8"));
        } finally {
            out.close();
        }
        if (!part.renameTo(new File(root(c), INDEX))) {
            throw new IOException("can't save " + INDEX);
        }
    }

    private static String text(InputStream in) throws IOException {
        return new String(Library.bytes(in), "UTF-8");
    }

    private static List<Country> countries(String s, Context c) throws JSONException, IOException {
        List<Country> l = new ArrayList<Country>();
        JSONArray a = new JSONArray(s);
        for (int i = 0; i < a.length(); i++) {
            l.add(country(a.getJSONObject(i), c));
        }
        return l;
    }

    private static Country country(JSONObject o, Context c) throws JSONException, IOException {
        Country n = new Country();
        n.code = o.getString("code");
        if (!n.code.matches("[A-Z]{2}")) {
            throw new IOException("not a country");
        }
        n.name = o.getString("name");
        JSONArray files = o.getJSONArray("files");
        for (int i = 0; i < files.length(); i++) {
            JSONArray f = files.getJSONArray(i);
            if (!f.getString(0).matches("[A-Za-z0-9]+\\.(map|geo|geo\\.z|json)")) {
                throw new IOException("not a map file");
            }
            n.files.add(f.getString(0));
            n.sizes.add(f.getLong(1));
            n.bytes += f.getLong(1);
            n.sums.add(f.getLong(2));
        }
        n.here = here(c, n.code);
        return n;
    }

    /** Fetches a country; false when it was stopped. Files that are here already are kept, so a download that broke off goes on where it was. */
    static boolean download(Context c, Country n, Progress progress) throws IOException {
        File folder = new File(root(c), n.code);
        folder.mkdirs();
        long done = 0;
        for (File f : folder.listFiles()) {
            done += f.length();
        }
        if (root(c).getUsableSpace() < n.bytes - done + 50000000) {
            throw new NoRoom();
        }
        done = 0;
        byte[] b = new byte[1 << 16];
        for (int i = 0; i < n.files.size(); i++) {          // list.json comes last and makes the country complete
            File to = new File(folder, n.files.get(i)), part = new File(folder, n.files.get(i) + ".part");
            long size = n.sizes.get(i);
            if (to.exists() && to.length() == size) {
                done += size;
                continue;
            }
            if (part.length() > size) {
                part.delete();
            }
            long have = part.length();
            if (have < size) {
                HttpURLConnection h = open(home + n.code + "/" + n.files.get(i), have);
                try {
                    boolean on = h.getResponseCode() == 206;        // else the server sends all of it again
                    have = on ? have : 0;
                    InputStream in = h.getInputStream();
                    FileOutputStream out = new FileOutputStream(part, on);
                    try {
                        for (int k = in.read(b); k > 0; k = in.read(b)) {
                            out.write(b, 0, k);
                            have += k;
                            if (!progress.at(done + have)) {
                                return false;
                            }
                        }
                    } finally {
                        out.close();
                    }
                } finally {
                    h.disconnect();
                }
            }
            if (part.length() < size) {
                throw new IOException("broke off: " + n.files.get(i));
            }
            if (part.length() > size || sum(part, b) != n.sums.get(i)) {
                part.delete();
                throw new IOException("damaged: " + n.files.get(i));
            }
            if (!part.renameTo(to)) {
                throw new IOException("can't save " + to);
            }
            done += size;
        }
        return true;
    }

    private static long sum(File f, byte[] b) throws IOException {
        CRC32 sum = new CRC32();
        InputStream in = new FileInputStream(f);
        try {
            for (int k = in.read(b); k > 0; k = in.read(b)) {
                sum.update(b, 0, k);
            }
        } finally {
            in.close();
        }
        return sum.getValue();
    }

    static void delete(Context c, String code) {
        File folder = new File(root(c), code);
        new File(folder, LIST).delete();        // first: from now on it isn't here any more
        File[] all = folder.listFiles();
        for (File f : all == null ? new File[0] : all) {
            f.delete();
        }
        folder.delete();
    }

    private static HttpURLConnection open(String address, long from) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(address).openConnection();
        h.setConnectTimeout(WAIT);
        h.setReadTimeout(WAIT);
        h.setRequestProperty("Accept-Encoding", "identity");
        if (from > 0) {
            h.setRequestProperty("Range", "bytes=" + from + "-");
        }
        int code = h.getResponseCode();
        if (code != 200 && code != 206) {
            h.disconnect();
            throw new IOException("answer " + code);
        }
        return h;
    }
}
