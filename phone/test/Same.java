package fr.nicolas.gpxwatch;
import java.util.*;
/** A number for everything the watch gets of some planned routes, to see that a change leaves it alike: "Same 49.41,2.82,49.35,2.90 ...". */
public class Same { public static void main(String[] a) throws Exception { MapShop shop=MapShop.get(new android.content.Context()); Router router=new Router(shop,new Cells(shop));
  for(String s:a){ String[] p=s.split(","); List<double[]> l=router.find(Double.parseDouble(p[0]),Double.parseDouble(p[1]),Double.parseDouble(p[2]),Double.parseDouble(p[3]),true); long t=System.currentTimeMillis(); Route r=Route.planned("x",l,shop); t=System.currentTimeMillis()-t;
    System.out.println(s+" way "+Integer.toHexString(Arrays.deepHashCode(l.toArray()))+" points "+Integer.toHexString(Arrays.hashCode(r.points))+" forks "+Integer.toHexString(Arrays.hashCode(r.forks))+" turns "+Arrays.hashCode(r.turns)+" climbs "+Arrays.hashCode(r.climbs)); System.err.println(t+" ms"); } } }
