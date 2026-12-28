package fr.nicolas.gpxwatch;
import java.io.*; import java.net.*; import java.util.*;
/** The phone side on a computer: the app's own classes behind a copy of its socket loop. args: folder, codes of departments ("02,95" or "-"), gpx...
 *  GET /choose?i=<id> switches a department on or off, as a tap in the app would. */
public class Fake { public static void main(String[] a) throws Exception {
  MapShop m=MapShop.get(new android.content.Context()); Library l=new Library(new File(a[0]));
  for(MapShop.Area r:m.all()) if(Arrays.asList(a[1].split(",")).contains(r.code)) System.out.println("choose "+r.name+" "+m.choose(r,true));
  if(System.getProperty("zone")!=null){ String[] z=System.getProperty("zone").split(","); MapShop.Zone q=m.measure("Zone",new double[]{Double.parseDouble(z[0])},new double[]{Double.parseDouble(z[1])},Integer.parseInt(z[2])); for(MapShop.Area p:q.parts) System.out.println("zone part "+p.code+" "+p.blocks.length+" blocks "+p.bytes); System.out.println("zone "+q.bytes()+" "+m.add(q)); }
  for(int i=2;i<a.length;i++) l.add(Route.read(new FileInputStream(a[i]),new File(a[i]).getName(),m));
  ServerSocket s=new ServerSocket(22223,50,InetAddress.getByName("127.0.0.1")); int delay=Integer.getInteger("delay",0);
  while(true){ final Socket c=s.accept(); new Thread(()->{ try{ BufferedReader in=new BufferedReader(new InputStreamReader(c.getInputStream())); String r=in.readLine(); for(String h=in.readLine();h!=null&&h.length()>0;h=in.readLine());
   if(r==null){c.close();return;} URI u=new URI(r.split(" ")[1]); int id=-1,n=-1,half=-1; String rep=null,app=null,names=""; boolean f=r.contains("f=1"); if(u.getRawQuery()!=null) for(String q:u.getRawQuery().split("&")){ q=URLDecoder.decode(q,"UTF-8"); if(q.startsWith("id="))id=Integer.parseInt(q.substring(3)); if(q.startsWith("i="))n=Integer.parseInt(q.substring(2)); if(q.startsWith("half="))half=Integer.parseInt(q.substring(5)); if(q.startsWith("app="))app=q.substring(4); if(q.startsWith("maps="))rep=q.substring(5); if(q.startsWith("names="))names=q.substring(6); if(q.startsWith("n="))half=Integer.parseInt(q.substring(2)); }
   String o; if(u.getPath().equals("/fixed")){ o=m.fixed(n,half,names); System.out.println(names+" "+m.builtIn()); } else if(u.getPath().equals("/unzone")){ m.remove(m.zones().get(0)); o="{}"; } else if(u.getPath().equals("/choose")){ o="{}"; for(MapShop.Area x:m.all()) if(x.id==n) o="{\"ok\":"+m.choose(x,!x.chosen)+"}"; } else o=l.answer(u.getPath(),id,n,half,rep,app,f,m);
   if(Boolean.getBoolean("big")&&half<0&&u.getPath().equals("/block")&&o!=null) o=o.replace("\"news\"","\"pad\":\""+new String(new char[60000]).replace("\0","x")+"\",\"news\"");   // too large for the watch
   if(delay>0) Thread.sleep(delay);
   System.out.println(System.currentTimeMillis()/1000%10000+" "+r.replace(" HTTP/1.1","")+" -> "+(o==null?"404":o.length()+" "+o.substring(0,Math.min(60,o.length())))+(m.speed()>0?" "+(int)m.speed()+" B/s":"")); byte[] b=(o==null?"{\"error\":true}":o).getBytes("UTF-8");
   c.getOutputStream().write(("HTTP/1.1 "+(o==null?"404 Not Found":"200 OK")+"\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: "+b.length+"\r\nConnection: close\r\n\r\n").getBytes()); c.getOutputStream().write(b); c.close(); }catch(Exception e){} }).start(); } } }
