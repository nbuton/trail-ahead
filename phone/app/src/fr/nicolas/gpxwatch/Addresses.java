package fr.nicolas.gpxwatch;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Looks up addresses, stations, stadiums and the like in France with the public service of IGN (Géoplateforme), which needs no key. It gets the typed text, never the position. */
final class Addresses {
    private static final String SERVICE = "https://data.geopf.fr/geocodage/search?index=address,poi&limit=6&q=";
    private static final int WAIT_MS = 10000;

    private Addresses() { }

    static List<Places.Place> find(String text) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(SERVICE + URLEncoder.encode(text, "UTF-8")).openConnection();
        c.setConnectTimeout(WAIT_MS);
        c.setReadTimeout(WAIT_MS);
        try {
            if (c.getResponseCode() != 200) {
                throw new IOException("addresses: " + c.getResponseCode());
            }
            return read(new String(Library.bytes(c.getInputStream()), "UTF-8"));
        } finally {
            c.disconnect();
        }
    }

    /** The places in an answer: GeoJSON, one feature for each. */
    static List<Places.Place> read(String answer) throws IOException {
        try {
            List<Places.Place> l = new ArrayList<Places.Place>();
            JSONArray features = new JSONObject(answer).getJSONArray("features");
            for (int i = 0; i < features.length(); i++) {
                JSONObject about = features.getJSONObject(i).getJSONObject("properties");
                JSONArray at = features.getJSONObject(i).getJSONObject("geometry").getJSONArray("coordinates");
                Places.Place p = new Places.Place();
                p.name = first(about, "name");
                String town = (first(about, "postcode") + " " + first(about, "city")).trim();
                p.department = town.isEmpty() ? null : town;
                p.lon = at.getDouble(0);
                p.lat = at.getDouble(1);
                l.add(p);
            }
            return l;
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    /** An address has one name and one town, other places have lists of them. */
    private static String first(JSONObject about, String key) {
        JSONArray l = about.optJSONArray(key);
        return l == null ? about.optString(key) : l.optString(0);
    }
}
