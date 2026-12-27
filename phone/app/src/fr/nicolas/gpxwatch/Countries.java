package fr.nicolas.gpxwatch;

import android.content.Context;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SequenceInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Maps on the phone: France and other countries, each downloaded once, when asked for. A country is a folder with its maps and list.json. */
final class Countries {
    /** The address that holds countries.json and a folder for each country except France (tools/countries.py of the watch app). */
    static String home = "https://raw.githubusercontent.com/nbuton/garmin-maps/main/";
    /** In this app: where the maps of France lie in the archive that holds them all, written by tools/archive.py. */
    static final String FRANCE = "france.json";
    static final String BORDERS = "XB";         // the "country" with the strips along the French border
    private static final String INDEX = "countries.json", LIST = "list.json", PACKED = ".z";
    private static final int WAIT = 20000;

    static final class Country {
        String code, name;
        long bytes;
        boolean here;               // on the phone
        private String archive;     // one file with everything in it, or null when each file has its own address
        private JSONArray list;     // with an archive: what goes into list.json
        final List<String> files = new ArrayList<String>();
        final List<Long> sizes = new ArrayList<Long>();
        private final List<Long> starts = new ArrayList<Long>(), sums = new ArrayList<Long>();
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
            if (f.getName().length() == 2 && new File(f, LIST).exists()) {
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

    /** France, and the other countries as they were the last time that the list was read. */
    static List<Country> known(Context c) throws IOException {
        File f = new File(root(c), INDEX);
        try {
            List<Country> l = new ArrayList<Country>();
            l.add(country(new JSONObject(text(c.getAssets().open(FRANCE))), c));
            if (f.exists()) {
                l.addAll(countries(text(new FileInputStream(f)), c));
            }
            return l;
        } catch (JSONException e) {
            f.delete();
            throw new IOException(e);
        }
    }

    /** Reads the list of the other countries again. Needs the internet. */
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
        n.archive = o.optString("archive", null);
        n.list = o.optJSONArray("list");
        JSONArray files = o.getJSONArray("files");
        for (int i = 0; i < files.length(); i++) {
            JSONArray f = files.getJSONArray(i);
            if (!f.getString(0).matches("[A-Za-z0-9]+\\.(map|geo|geo\\.z|json)")) {
                throw new IOException("not a map file");
            }
            n.files.add(f.getString(0));
            n.sizes.add(f.getLong(1));
            n.bytes += f.getLong(1);
            if (n.archive != null) {
                n.starts.add(f.getLong(2));
                n.sums.add(f.getLong(3));
            }
        }
        n.here = here(c, n.code);
        return n;
    }

    /** A download that can jump forward; it asks the server again only when the jump is a long one. */
    private static final class Source {
        private HttpURLConnection h;
        private InputStream in;
        private String address;
        private long at;

        /** Goes to a place in the file at the address. */
        void go(String to, long from) throws IOException {
            if (h == null || !to.equals(address) || from < at || from - at > 1000000) {
                close();
                h = open(to, from);
                address = to;
                at = h.getResponseCode() == 206 ? from : 0;     // a server that can't go on from there sends all of it
                in = h.getInputStream();
            }
            byte[] b = new byte[1 << 14];
            while (at < from) {
                read(b, (int) Math.min(b.length, from - at));
            }
        }

        int read(byte[] b, int most) throws IOException {
            int k = in.read(b, 0, most);
            if (k <= 0) {
                throw new IOException("broke off");
            }
            at += k;
            return k;
        }

        void close() {
            if (h != null) {
                h.disconnect();
                h = null;
            }
        }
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
        Source source = new Source();
        try {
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
                    source.go(n.archive != null ? n.archive : home + n.code + "/" + n.files.get(i), (n.archive != null ? n.starts.get(i) : 0) + have);
                    FileOutputStream out = new FileOutputStream(part, true);
                    try {
                        while (have < size) {
                            int k = source.read(b, (int) Math.min(b.length, size - have));
                            out.write(b, 0, k);
                            have += k;
                            if (!progress.at(done + have)) {
                                return false;
                            }
                        }
                    } finally {
                        out.close();
                    }
                }
                if (n.archive != null && sum(part, b) != n.sums.get(i)) {
                    part.delete();
                    throw new IOException("damaged: " + n.files.get(i));
                }
                if (!part.renameTo(to)) {
                    throw new IOException("can't save " + to);
                }
                done += size;
            }
        } finally {
            source.close();
        }
        if (n.list != null) {
            finish(folder, n.list.toString().getBytes("UTF-8"));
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

    /** Writes list.json, which makes a country complete. */
    private static void finish(File folder, byte[] list) throws IOException {
        File part = new File(folder, LIST + ".part");
        FileOutputStream out = new FileOutputStream(part);
        try {
            out.write(list);
        } finally {
            out.close();
        }
        if (!part.renameTo(new File(folder, LIST))) {
            throw new IOException("can't save " + LIST);
        }
    }

    /** Copies the maps of France out of the separate maps app of earlier versions, which can go then; false when it was stopped. */
    static boolean adopt(Context c, MapShop.Files from, Progress progress) throws IOException {
        File folder = new File(root(c), "FR.new");
        clear(folder);
        delete(c, "FR");                        // what is there of a download that broke off
        byte[] list = Library.bytes(from.open(LIST));
        try {
            JSONArray maps = new JSONArray(new String(list, "UTF-8"));
            long bytes = 0, done = 0;
            for (int i = 0; i < maps.length(); i++) {
                bytes += maps.getJSONObject(i).getLong("bytes");
            }
            if (root(c).getUsableSpace() < bytes * 4 / 3 + 50000000) {      // with the other files
                throw new NoRoom();
            }
            folder.mkdirs();
            byte[] b = new byte[1 << 16];
            for (int i = 0; i < maps.length(); i++) {
                String code = maps.getJSONObject(i).getString("code");
                for (String name : new String[] {code + ".geo", code + ".map"}) {
                    boolean pack = name.endsWith(".geo");
                    Deflater packer = new Deflater(Deflater.BEST_SPEED, true);
                    InputStream in = from.open(name);
                    OutputStream out = new BufferedOutputStream(new FileOutputStream(new File(folder, pack ? name + PACKED : name)), b.length);
                    if (pack) {
                        out = new DeflaterOutputStream(out, packer, b.length);
                    }
                    try {
                        for (int k = in.read(b); k > 0; k = in.read(b)) {
                            out.write(b, 0, k);
                            done += pack ? 0 : k;
                            if (!progress.at((long) (100.0 * done / bytes))) {
                                return false;
                            }
                        }
                    } finally {
                        in.close();
                        out.close();
                        packer.end();
                    }
                }
                if (new File(folder, code + ".map").length() != maps.getJSONObject(i).getLong("bytes")) {
                    throw new IOException("incomplete: " + code);
                }
            }
            finish(folder, list);
            if (!folder.renameTo(new File(root(c), "FR"))) {
                throw new IOException("can't save FR");
            }
            return true;
        } catch (JSONException e) {
            throw new IOException(e);
        } finally {
            clear(folder);                      // nothing is left of it when all went well
        }
    }

    static void delete(Context c, String code) {
        clear(new File(root(c), code));
    }

    private static void clear(File folder) {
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
