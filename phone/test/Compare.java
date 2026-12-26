package fr.nicolas.gpxwatch;
import java.io.*; import java.util.*;
/** Prints routes as the app prepares them, to compare with tools/gpx.py. */
public class Compare { public static void main(String[] a) throws Exception {
  MapShop m=MapShop.get(new android.content.Context());
  for(String f:a){ Route r=Route.read(new FileInputStream(f),new File(f).getName(),m);
   System.out.println("{\"name\":\""+r.name+"\",\"x0\":"+r.x0+",\"y0\":"+r.y0+",\"s\":"+r.scale+",\"u\":"+r.unit+",\"length\":"+r.length+",\"up\":"+r.up+",\"climbs\":"+Arrays.toString(r.climbs)+",\"turns\":"+Arrays.toString(r.turns)+",\"points\":\""+Base64.getEncoder().encodeToString(r.points)+"\"}"); }}}
