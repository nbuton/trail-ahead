package fr.nicolas.gpxwatch;
import java.io.*; import java.util.*;
/** Zones and the place search on a computer. */
public class Check { public static void main(String[] a) throws Exception {
  Places p=new Places(new FileInputStream("app/assets/places.txt"));
  for(String s:new String[]{"chamonix","le puy en ve","St-Dié","besancon","45.92, 6,87","Puy","xx yy"}){ StringBuilder b=new StringBuilder(s+" ->"); for(Places.Place q:p.find(s,5)) b.append(" "+q.name+"("+q.department+")"); System.out.println(b); }
  MapShop m=MapShop.get(new android.content.Context());
  double[][] c={{45.83,6.86},{45.92,6.87},{47.22,-1.55},{42.70,0.0},{48.85,2.35},{43.29,5.37}}; 
  for(double[] q:c){ StringBuilder b=new StringBuilder(Arrays.toString(q)); for(int km:new int[]{5,10,15,20,30,40}){ long t=System.currentTimeMillis(); MapShop.Zone z=m.measure("x",new double[]{q[0]},new double[]{q[1]},km); b.append(String.format(" | %d km %.1f MB %d parts %d ms",km,z.bytes()/1e6,z.parts.size(),System.currentTimeMillis()-t)); } System.out.println(b); }
  System.out.println("sea "+m.measure("x",new double[]{46},new double[]{-5},10).parts.size());
  // adding, reloading from what was saved, removing
  android.content.Context.Memory mem=new android.content.Context.Memory(); File fr=new File(new android.content.Context().getFilesDir(),"countries/FR"); MapShop.Files f=new MapShop.Files(){ public InputStream open(String n) throws IOException{ return n.equals("steps.json")||n.equals("builtin.txt")?new FileInputStream("app/assets/"+n):Countries.file(fr,n);} public List<InputStream> lists(){ try{ return Arrays.asList(open("list.json")); }catch(IOException e){ throw new RuntimeException(e);} } };
  MapShop s=new MapShop(f,mem); MapShop.Zone z=s.measure("Zone",new double[]{45.57},new double[]{2.81},20); System.out.println("add "+s.add(z)+" "+s.wanted()+" pending "+s.pending());
  for(MapShop.Area r:z.parts) s.report(r.id+"."+r.version+".40"); MapShop s2=new MapShop(f,mem);
  System.out.println("saved "+s2.wanted()+" "+s2.zones().get(0).bytes()+"="+z.bytes()+" percent "+s2.zones().get(0).percent()+" describe same "+s2.describe(z.parts.get(0).id).toString().equals(s.describe(z.parts.get(0).id).toString()));
  s2.remove(s2.zones().get(0)); System.out.println("removing "+s2.zones().size()+" pending "+s2.pending()+" "+s2.wanted()); s2.report(""); System.out.println("removed "+s2.zones().size()+" pending "+s2.pending()+" "+new MapShop(f,mem).zones().size());
  // along a route; a new route goes to the map and the slope screen, or to one of them
  File d=new File("/tmp/gpxwatch-check/r"); if(d.exists()) for(File x:d.listFiles()) x.delete(); new File("/tmp/gpxwatch-check/watchapps.txt").delete(); Library l=new Library(d); Library.Entry e=l.add(Route.read(new FileInputStream(a[0]),"r.gpx",m));
  double[][] w=e.places(250); System.out.println("places "+w[0].length+" first "+w[0][0]+","+w[1][0]); for(int km:new int[]{1,3,5}) System.out.println("along "+km+" km: "+m.measure("t",w[0],w[1],km).bytes()+" "+m.measure("t",w[0],w[1],km).builtIn);
  l.answer("/route",-1,-1,-1,"","montee",true,m); for(String app:new String[]{"carte","pente","montee"}){ System.out.println(app+" gets "+l.answer("/route",-1,-1,-1,"",app,true,m)); l.answer("/done",e.id,-1,-1,null,app,true,m); System.out.println("  then "+l.answer("/route",-1,-1,-1,"",app,true,m)+" pending "+l.pending()); }
  l=new Library(d); System.out.println("reloaded sent "+l.all().get(0).sentTo+" pending "+l.pending()+" forks "+l.all().get(0).forks.length); l.setFor(e.id,true,false); System.out.println("map only: pente "+l.answer("/route",-1,-1,-1,"","pente",true,m)); l.setSent(e.id,null); System.out.println("again "+l.pending()+", an old map app gets parts "+l.answer("/route",-1,-1,-1,"","carte",false,m).replaceAll(".*parts","parts"));
}}
