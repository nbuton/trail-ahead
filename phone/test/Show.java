package fr.nicolas.gpxwatch;
import java.io.*; import java.util.*; import java.awt.*; import java.awt.image.*;
/** Forks of a route, listed and drawn: args route.gpx out.png [how many]. */
public class Show { public static void main(String[] a) throws Exception {
  MapShop m=MapShop.get(new android.content.Context()); long t=System.currentTimeMillis(); Route r=Route.read(new FileInputStream(a[0]),"r.gpx",m);
  byte[] f=r.forks; int n=0,amb=0; java.util.List<int[]> at=new ArrayList<>(); for(int o=0;o<f.length;o+=6+9*(1+f[o+5])){ at.add(new int[]{o}); n++; if((f[o+4]>>4)>0) amb++; }
  System.out.println(r.name+" "+r.length+" m, points "+r.points.length/10+", turns before "+r.turns.length/2+", forks "+n+" of them close "+amb+", bytes "+f.length+", ms "+(System.currentTimeMillis()-t));
  int from=a.length>3?Integer.parseInt(a[3]):0; int k=Math.min(n-from,Integer.parseInt(a.length>2?a[2]:"12")),W=300; BufferedImage im=new BufferedImage(W*6,W*((k+5)/6),1); Graphics2D g=im.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
  double mpu=40075016.7/(1<<25)*Math.cos(Math.toRadians(Double.parseDouble(a.length>4?a[4]:"49.4")));
  for(int i=0;i<k;i++){ int o=at.get(i+from)[0]; int d=((f[o]&255)|(f[o+1]&255)<<8)*r.unit; int cx=W*(i%6)+W/2,cy=W*(i/6)+W/2; g.setClip(cx-W/2+2,cy-W/2+2,W-4,W-4); g.setColor(Color.WHITE); g.fillRect(cx-W/2,cy-W/2,W,W);
   int p=0; while(p<r.points.length/10-2&&r.get(p+1,4)*r.unit<d) p++; double q=(d-r.get(p,4)*r.unit)/(double)Math.max(1,(r.get(p+1,4)-r.get(p,4))*r.unit); double x=r.x0+r.scale*(r.get(p,0)+q*(r.get(p+1,0)-r.get(p,0))),y=r.y0+r.scale*(r.get(p,2)+q*(r.get(p+1,2)-r.get(p,2)));
   double S=1.3; Ways w=m.ways(new double[]{x},new double[]{y},200,new ArrayList<MapData>(),new ArrayList<double[]>()); g.setColor(Color.GRAY); g.setStroke(new BasicStroke(3)); for(Ways.Way v:w.near(x,y,200)) for(int j=1;j<v.x.length;j++) g.drawLine((int)(cx+(v.x[j-1]-x)*mpu*S),(int)(cy+(v.y[j-1]-y)*mpu*S),(int)(cx+(v.x[j]-x)*mpu*S),(int)(cy+(v.y[j]-y)*mpu*S));
   g.setColor(Color.MAGENTA); g.setStroke(new BasicStroke(1.5f)); for(int j=Math.max(1,p-15);j<Math.min(r.points.length/10,p+15);j++){ double u=(r.get(j,4)*r.unit-d); if(u>150)break; g.drawLine((int)(cx+(r.x0+r.scale*r.get(j-1,0)-x)*mpu*S),(int)(cy+(r.y0+r.scale*r.get(j-1,2)-y)*mpu*S),(int)(cx+(r.x0+r.scale*r.get(j,0)-x)*mpu*S),(int)(cy+(r.y0+r.scale*r.get(j,2)-y)*mpu*S)); }
   for(int b=0;b<=f[o+5];b++){ int z=o+6+9*b; g.setColor(b==0?new Color(0,150,0):Color.RED); for(int j=0;j<4;j++) g.fillOval((int)(cx+(f[o+2]+f[z+1+2*j])*S)-3,(int)(cy+(f[o+3]+f[z+2+2*j])*S)-3,7,7); double an=Math.toRadians(2*f[z]); g.setStroke(new BasicStroke(b==0?5:3)); g.drawLine(cx+W/2-45,cy+W/2-45,(int)(cx+W/2-45+34*Math.sin(an)),(int)(cy+W/2-45-34*Math.cos(an))); }
   g.setColor(Color.BLACK); g.drawLine(cx+W/2-45,cy+W/2-45,cx+W/2-45,cy+W/2-8); g.drawString(d+" m  "+(f[o+4]&15)+"/"+(f[o+4]>>4&15),cx-W/2+8,cy-W/2+18); }
  javax.imageio.ImageIO.write(im,"png",new File(a[1])); }}
