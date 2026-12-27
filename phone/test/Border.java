package fr.nicolas.gpxwatch;
import java.io.*; import java.util.*;
/** A zone across the border moves from the strip to the whole country when that arrives. Needs FR, XB and CH in $PHONE/countries. */
public class Border { public static void main(String[] a) throws Exception {
  File ch=new File(Phone.c.getFilesDir(),"countries/CH"), away=new File(Phone.c.getFilesDir(),"CH"); ch.renameTo(away); android.content.Context.Memory mem=new android.content.Context.Memory(); MapShop m=new MapShop(Phone.files,mem);
  MapShop.Zone z=m.measure("Zone",new double[]{46.0},new double[]{6.95},10); StringBuilder b=new StringBuilder(); for(MapShop.Area p:z.parts) b.append(p.code+" "); Phone.check("cut from "+b,b.toString().contains("CHF")); m.add(z); for(MapShop.Area p:z.parts) m.report(p.id+"."+p.version+".100"); String before=m.wanted().toString();
  away.renameTo(ch); m.reload(); b=new StringBuilder(); for(MapShop.Area p:m.zones().get(0).parts) b.append(p.code+" "); Phone.check("then from "+b,!b.toString().contains("CHF")&&b.toString().contains("C0")&&b.toString().contains("74")); Phone.check("the watch hears of it",m.hasNews()&&m.pending()); System.out.println("       "+before+" becomes "+m.wanted());
  String now=m.wanted().toString(); Phone.check("saved",new MapShop(Phone.files,mem).wanted().toString().equals(now)); } }
