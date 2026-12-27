package fr.nicolas.gpxwatch;
import java.io.*; import java.util.*; import java.net.*; import com.sun.net.httpserver.*;
/** Downloads a country from a folder served here, breaks off once, and measures zones along routes. args: folder gpx... */
public class Zones { static Countries.Country listed(android.content.Context c) throws IOException { Countries.refresh(c); for(Countries.Country k:Countries.known(c)) if(k.code.equals("XB")) return k; return null; }
 public static void main(String[] a) throws Exception {
  File home=new File("/tmp/apphome"); android.content.Context c=new android.content.Context(); Countries.delete(c,"XB");
  final int[] n={0}; HttpServer s=HttpServer.create(new InetSocketAddress("127.0.0.1",8099),0); s.createContext("/",x->{ File f=new File(a[0]+x.getRequestURI().getPath()); String r=x.getRequestHeaders().getFirst("Range"); long from=r==null?0:Long.parseLong(r.replaceAll("\\D","")); System.out.println("  GET "+f.getName()+" from "+from); x.sendResponseHeaders(from>0?206:200,f.length()-from); try(InputStream in=new FileInputStream(f);OutputStream o=x.getResponseBody()){ in.skip(from); byte[] b=new byte[65536]; for(int k;(k=in.read(b))>0;) o.write(b,0,k);} catch(IOException e){} }); s.start();
  Countries.home="http://127.0.0.1:8099/"; Countries.Country k=listed(c); System.out.println(k.name+" "+k.bytes+" here "+k.here);
  Countries.download(c,k,b->b<5000000); System.out.println("stopped, here "+listed(c).here); Countries.download(c,k,b->true); System.out.println("here "+listed(c).here); s.stop(0);
  MapShop m=MapShop.get(c); System.out.println(m.all().size()+" maps"); Library l=new Library(new File("/tmp/zlib"+System.nanoTime()+"/r"));
  for(int i=1;i<a.length;i++){ Route r=Route.read(new FileInputStream(a[i]),a[i],m); double[][] w=l.add(r).places(250); StringBuilder b=new StringBuilder(r.name+" "+r.length/1000+" km"); for(int km:new int[]{1,2,3,5,10,15,20}){ MapShop.Zone z=m.measure("t",w[0],w[1],km); b.append(String.format(" | %d km %.1f MB",km,z.bytes()/1e6)); for(MapShop.Area p:z.parts) if(km==5) b.append(" "+p.code); } System.out.println(b); }
  Countries.delete(c,"XB"); m.reload(); System.out.println(m.all().size()+" maps after deleting"); System.exit(0); }}
