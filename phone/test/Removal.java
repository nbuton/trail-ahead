package fr.nicolas.gpxwatch;
import java.io.*; import java.nio.file.*;
/** Deleting a route here also deletes it on the watch, whatever happens in between: args route.gpx */
public class Removal {
  static MapShop m; static Library l; static File d;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok     " : "FAILED ") + what); if (!ok) System.exit(1); }
  static String call(String app) { return l.answer("/route", -1, -1, -1, "", app, true, m); }
  static Library.Entry add(String f) throws Exception { return l.add(Route.read(new FileInputStream(f), "r.gpx", m)); }
  static void send(Library.Entry e, String... apps) { for (String a : apps) { call(a); l.answer("/done", e.id, -1, -1, null, a, true, m); } }
  static void later() throws Exception { java.lang.reflect.Field f = Library.class.getDeclaredField("told"); f.setAccessible(true); for (java.util.Map.Entry<String, Long> t : ((java.util.Map<String, Long>) f.get(l)).entrySet()) t.setValue(t.getValue() - 60000); }
  public static void main(String[] a) throws Exception {
    m = MapShop.get(new android.content.Context()); d = new File(Files.createTempDirectory("removal").toFile(), "r"); l = new Library(d);
    Library.Entry e = add(a[0]); send(e, "carte", "pente"); check("sent, nothing left to do", !l.pending());
    l.remove(e.id); check("deleted: the watch must still hear of it", l.pending() && l.removing());
    l = new Library(d); check("also after the app was closed", l.pending());
    check("the watch is told to keep none", call("carte").contains("\"routes\":[]")); check("one call is not enough: a run may be going on", l.removing());
    later(); call("carte"); check("nor are calls a minute apart", l.removing());
    call("carte"); check("the slope still has it", l.removing()); call("pente"); call("pente"); check("gone from both", !l.pending() && !new Library(d).pending());
    e = add(a[0]); send(e, "carte", "pente"); l.setFor(e.id, true, false); check("unticked: slope waits, map does not", l.removing(e, false) && !l.removing(e, true));
    l.setFor(e.id, true, true); check("ticked again", !l.removing() && l.pending()); send(e, "pente"); check("sent again", !l.pending());
    Library.Entry n = add(a[0]); check("another route takes its place: nothing to remove by hand", l.pending() && !l.removing()); send(n, "carte", "pente"); check("replaced", !l.pending());
    l.remove(e.id); check("deleting one that is not on the watch", !l.pending());
    call("carte"); l.remove(n.id); Library.Entry k = add(a[0]); call("carte"); l.remove(k.id); l.answer("/done", k.id, -1, -1, null, "carte", true, m); check("deleted while on its way", l.removing()); call("carte"); call("carte"); call("pente"); call("pente"); check("gone", !l.pending());
    k = add(a[0]); send(k, "carte", "pente"); new File(d.getParentFile(), "watchhas.txt").delete(); l = new Library(d); l.remove(k.id); check("a route sent by version 1.5", l.removing());
    l.answer("/route", -1, -1, -1, "", "carte", false, m); l.answer("/route", -1, -1, -1, "", "pente", false, m); check("old watch apps never delete, so nothing waits for them", !l.pending());
  }
}
