package fr.nicolas.gpxwatch;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;

/** The towns and villages of France and of the countries on the phone, to find a point without internet. The list is made by tools/places.py. */
final class Places {
    static final class Place {
        String name, department;        // or the two letters of a country
        double lat, lon;
    }

    private static final Pattern POINT = Pattern.compile("\\s*(-?\\d{1,2}[.,]\\d+)\\s*[;,\\s]\\s*(-?\\d{1,3}[.,]\\d+)\\s*");
    private final List<Place> places = new ArrayList<Place>();      // France first, and in each country the largest
    private final List<String> plain = new ArrayList<String>();

    Places(InputStream in) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        try {
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                String[] w = line.split("\t");
                Place p = new Place();
                p.name = w[0];
                p.department = w[1];
                p.lat = Double.parseDouble(w[2]);
                p.lon = Double.parseDouble(w[3]);
                places.add(p);
                plain.add(plain(p.name));
            }
        } finally {
            r.close();
        }
    }

    /** Adds the places of another country, from the places.json that its maps come with. */
    void add(InputStream in, String country) throws IOException {
        try {
            JSONArray l = new JSONArray(new String(Library.bytes(in), "UTF-8"));
            for (int i = 0; i < l.length(); i++) {
                JSONArray a = l.getJSONArray(i);
                Place p = new Place();
                p.name = a.getString(0);
                p.department = country;
                p.lat = a.getDouble(1);
                p.lon = a.getDouble(2);
                places.add(p);
                plain.add(plain(p.name));
            }
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    /** Places that start with the text, then those that have it further on. A pair of numbers is a point itself. */
    List<Place> find(String text, int most) {
        List<Place> l = new ArrayList<Place>();
        Matcher m = POINT.matcher(text);
        if (m.matches()) {
            Place p = new Place();
            p.name = m.group(1).replace(',', '.') + ", " + m.group(2).replace(',', '.');
            p.lat = Double.parseDouble(m.group(1).replace(',', '.'));
            p.lon = Double.parseDouble(m.group(2).replace(',', '.'));
            l.add(p);
            return l;
        }
        String s = plain(text);
        if (s.length() < 2) {
            return l;
        }
        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < plain.size() && l.size() < most; i++) {
                String p = plain.get(i);
                boolean same = p.equals(s), start = p.startsWith(s);
                if (round == 0 ? same : round == 1 ? start && !same : !start && p.contains(" " + s)) {
                    l.add(places.get(i));
                }
            }
        }
        return l;
    }

    private static String plain(String s) {
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        t = t.replace("œ", "oe").replaceAll("[^a-z0-9]+", " ").trim();
        return t.replaceAll("\\bste\\b", "sainte").replaceAll("\\bst\\b", "saint");
    }
}
