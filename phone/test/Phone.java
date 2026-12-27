package fr.nicolas.gpxwatch;
import java.io.*; import java.util.*;
/** Maps on the phone: downloads France from the release for real (900 MB), breaks off, takes over the old app's maps, and what happens to zones when
 *  maps go. args: folder with the maps of the old app. Use -Dhome=... for a new, empty folder. */
public class Phone {
  static android.content.Context c = new android.content.Context();
  static void check(String what, boolean ok) { System.out.println((ok ? "ok     " : "FAILED ") + what); if (!ok) System.exit(1); }
  static byte[] all(InputStream in) throws IOException { return Library.bytes(in); }
  static void same(final String old) throws Exception {
    File fr = new File(c.getFilesDir(), "countries/FR"); int n = 0;
    for (File f : new File(old).listFiles()) if (!f.getName().equals("list.json")) { if (!Arrays.equals(all(new FileInputStream(f)), all(Countries.file(fr, f.getName())))) check("same " + f, false); n++; }
    check(n + " files are the same as in the old app", n == 194);
  }
  public static void main(final String[] a) throws Exception {
    final MapShop.Files old = new MapShop.Files() { public InputStream open(String n) throws IOException { return new FileInputStream(a[0] + "/" + n); } public List<InputStream> lists() { return null; } };
    MapShop.Files files = new MapShop.Files() {
      public InputStream open(String n) throws IOException { if (n.equals("steps.json")) return new FileInputStream("app/assets/" + n); if (n.equals("builtin.txt")) return new ByteArrayInputStream(new byte[0]);
        for (File f : Countries.folders(c)) { InputStream in = Countries.file(f, n); if (in != null) return in; } throw new FileNotFoundException(n); }
      public List<InputStream> lists() { List<InputStream> l = new ArrayList<>(); try { for (File f : Countries.folders(c)) l.add(Countries.file(f, "list.json")); } catch (IOException e) { throw new RuntimeException(e); } return l; } };
    Countries.Country fr = Countries.known(c).get(0); check("France is offered without internet, " + fr.bytes / 1000000 + " MB", fr.code.equals("FR") && !fr.here);
    long t = System.currentTimeMillis();
    check("stopped in the middle of a file", !Countries.download(c, fr, b -> b < 123456789)); check("not there yet", !Countries.here(c, "FR"));
    final long[] first = {0}; check("complete", Countries.download(c, fr, b -> { if (first[0] == 0) first[0] = b; return true; }));
    check("went on at " + first[0] / 1000000 + " MB, " + (System.currentTimeMillis() - t) / 1000 + " s in all", first[0] > 123000000); same(a[0]);
    android.content.Context.Memory mem = new android.content.Context.Memory(); MapShop m = new MapShop(files, mem);
    MapShop.Zone z = m.measure("Zone", new double[] {45.92}, new double[] {6.87}, 10); check("zone " + z.bytes() + " bytes", m.add(z));
    for (MapShop.Area p : z.parts) m.report(p.id + "." + p.version + ".100"); String wanted = m.wanted().toString(); check("on the watch: " + wanted, !m.pending() && wanted.length() > 4);
    Countries.delete(c, "FR"); m.reload(); check("France deleted: the watch keeps the zone", m.all().isEmpty() && m.zones().get(0).missing() && m.wanted().toString().equals(wanted) && !m.pending());
    m = new MapShop(files, mem); check("also after a restart", m.wanted().toString().equals(wanted) && m.zones().get(0).percent() == 100);
    check("taking over can stop", !Countries.adopt(c, old, p -> p < 40)); check("and leaves nothing", !Countries.here(c, "FR") && !new File(c.getFilesDir(), "countries/FR.new").exists());
    t = System.currentTimeMillis(); check("taken over", Countries.adopt(c, old, p -> true)); System.out.println("       in " + (System.currentTimeMillis() - t) / 1000 + " s"); same(a[0]);
    m.reload(); check("the zone has its maps again", !m.zones().get(0).missing() && m.wanted().toString().equals(wanted));
    m.remove(m.zones().get(0)); check("deleting it", m.pending()); m.report(""); check("gone", m.zones().isEmpty());
  }
}
