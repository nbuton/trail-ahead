package fr.nicolas.gpxwatch;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Maps of other countries, downloaded once and then kept on the phone. A country is a folder with its maps and list.json. */
final class Countries {
    /** The address that holds countries.json and a folder for each country (tools/countries.py of the watch app). */
    static String home = "https://raw.githubusercontent.com/nbuton/garmin-maps/main/";
    private static final int WAIT = 20000;

    static final class Country {
        String code, name;
        long bytes;
        boolean here;               // on the phone
        final List<String> files = new ArrayList<String>();
        final List<Long> sizes = new ArrayList<Long>();
    }

    interface Progress {
        /** Returns false to stop. */
        boolean at(long bytes);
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
            if (new File(f, "list.json").exists()) {
                l.add(f);
            }
        }
        return l;
    }

    /** What can be downloaded, and what is here already. Needs the internet. */
    static List<Country> offered(Context c) throws IOException {
        List<Country> l = new ArrayList<Country>();
        try {
            JSONArray a = new JSONArray(new String(Library.bytes(open("countries.json", 0).getInputStream()), "UTF-8"));
            for (int i = 0; i < a.length(); i++) {
                l.add(country(a.getJSONObject(i), c));
            }
        } catch (JSONException e) {
            throw new IOException(e);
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
            String file = files.getJSONArray(i).getString(0);
            if (!file.matches("[A-Za-z0-9]+\\.(map|geo|json)")) {
                throw new IOException("not a map file");
            }
            n.files.add(file);
            n.sizes.add(files.getJSONArray(i).getLong(1));
            n.bytes += files.getJSONArray(i).getLong(1);
        }
        n.here = new File(new File(root(c), n.code), "list.json").exists();
        return n;
    }

    /** Fetches a country. Files that are here already are kept, so a download that broke off goes on where it was. */
    static void download(Context c, Country n, Progress progress) throws IOException {
        if (root(c).getUsableSpace() < n.bytes + 50000000) {
            throw new IOException("no room on the phone");
        }
        File folder = new File(root(c), n.code);
        folder.mkdirs();
        long done = 0;
        byte[] b = new byte[1 << 16];
        for (int i = 0; i < n.files.size(); i++) {          // list.json comes last and makes the country complete
            File to = new File(folder, n.files.get(i)), part = new File(folder, n.files.get(i) + ".part");
            if (to.exists() && to.length() == n.sizes.get(i)) {
                done += to.length();
                continue;
            }
            long have = part.length();
            if (have > n.sizes.get(i)) {
                part.delete();
                have = 0;
            }
            if (have < n.sizes.get(i)) {
                HttpURLConnection h = open(n.code + "/" + n.files.get(i), have);
                try {
                    boolean on = h.getResponseCode() == 206;    // the server goes on from there
                    if (!on) {
                        have = 0;
                    }
                    InputStream in = h.getInputStream();
                    FileOutputStream out = new FileOutputStream(part, on);
                    try {
                        for (int k = in.read(b); k > 0; k = in.read(b)) {
                            out.write(b, 0, k);
                            have += k;
                            if (!progress.at(done + have)) {
                                return;
                            }
                        }
                    } finally {
                        out.close();
                    }
                } finally {
                    h.disconnect();
                }
            }
            if (part.length() != n.sizes.get(i)) {
                part.delete();
                throw new IOException("incomplete: " + n.files.get(i));
            }
            if (!part.renameTo(to)) {
                throw new IOException("can't save " + to);
            }
            done += to.length();
        }
    }

    static void delete(Context c, String code) {
        File folder = new File(root(c), code);
        new File(folder, "list.json").delete();             // first: from now on it isn't here any more
        File[] all = folder.listFiles();
        for (File f : all == null ? new File[0] : all) {
            f.delete();
        }
        folder.delete();
    }

    private static HttpURLConnection open(String path, long from) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(home + path).openConnection();
        h.setConnectTimeout(WAIT);
        h.setReadTimeout(WAIT);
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
