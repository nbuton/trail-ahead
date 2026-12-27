package fr.nicolas.gpxwatch;
import java.io.*; import java.util.*;
/** Maps on the phone, with the real maps of France (900 MB) from the internet: downloads them, breaks off, and what happens to zones when maps go. Deletes what is in the phone folder first. */
public class Phone {
  static android.content.Context c = new android.content.Context();
  static void check(String what, boolean ok) { System.out.println((ok ? "ok     " : "FAILED ") + what); if (!ok) System.exit(1); }
  static Countries.Country france() throws IOException { for (Countries.Country n : Countries.known(c)) if (n.code.equals("FR")) return n; return null; }
  static MapShop.Files files = new MapShop.Files() {
    public InputStream open(String n) throws IOException { if (n.equals("steps.json")) return new FileInputStream("app/assets/" + n); if (n.equals("builtin.txt")) return new ByteArrayInputStream(new byte[0]);
      for (File f : Countries.folders(c)) { InputStream in = Countries.file(f, n); if (in != null) return in; } throw new FileNotFoundException(n); }
    public List<InputStream> lists() { List<InputStream> l = new ArrayList<>(); try { for (File f : Countries.folders(c)) l.add(Countries.file(f, "list.json")); } catch (IOException e) { throw new RuntimeException(e); } return l; } };
  public static void main(String[] a) throws Exception {
    for (File f : Countries.folders(c)) Countries.delete(c, f.getName());
    Countries.delete(c, "FR"); Countries.refresh(c); Countries.Country fr = france(); check("France is offered, " + fr.bytes / 1000000 + " MB", !fr.here);
    long t = System.currentTimeMillis();
    check("stopped in the middle of a file", !Countries.download(c, fr, b -> b < 123456789)); check("not there yet", !Countries.here(c, "FR"));
    long[] first = {0}; check("complete", Countries.download(c, fr, b -> { if (first[0] == 0) first[0] = b; return true; }));
    check("went on at " + first[0] / 1000000 + " MB, " + (System.currentTimeMillis() - t) / 1000 + " s in all", first[0] > 123000000 && france().here);
    android.content.Context.Memory mem = new android.content.Context.Memory(); MapShop m = new MapShop(files, mem); int maps = 0;
    for (MapShop.Area r : m.all()) { m.data(r); maps++; } check(maps + " maps can be read", maps == 97);
    MapShop.Zone z = m.measure("Zone", new double[] {45.92}, new double[] {6.87}, 10); check("zone " + z.bytes() + " bytes", m.add(z));
    StringBuilder all = new StringBuilder(); for (MapShop.Area p : z.parts) all.append(p.id).append(".").append(p.version).append(".100,"); m.report(all.toString()); String wanted = m.wanted().toString(); check("on the watch: " + wanted, !m.pending() && wanted.length() > 4);
    File folder = new File(c.getFilesDir(), "countries/FR"), away = new File(c.getFilesDir(), "away"); folder.renameTo(away);
    m.reload(); check("France gone: the watch keeps the zone", m.all().isEmpty() && m.zones().get(0).missing() && m.wanted().toString().equals(wanted) && !m.pending());
    m = new MapShop(files, mem); check("also after a restart", m.wanted().toString().equals(wanted) && m.zones().get(0).percent() == 100);
    away.renameTo(folder); m.reload(); check("the zone has its maps again", !m.zones().get(0).missing() && m.wanted().toString().equals(wanted));
    m.remove(m.zones().get(0)); check("deleting it", m.pending()); m.report(""); check("gone", m.zones().isEmpty());
  }
}
