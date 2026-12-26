"""Prepare GPX routes for the watch: python3 tools/gpx.py race.gpx [more.gpx]

Each route becomes one resource: points with distance, height and climb so far, plus lists of climbs and turns.
point: u16 x, u16 y (units of `s` map units from x0, y0), u16 distance (units of `u` metres), i16 height (m), u16 climb so far (m)"""
import argparse, base64, glob, json, math, os, shutil, struct, zlib, xml.etree.ElementTree as ET
import numpy as np
WORLD=1<<25
def read(f):
    r=ET.parse(f).getroot(); tag=lambda e: e.tag.split("}")[-1]; name=None; p=[]
    for e in r.iter():
        if tag(e) in("trk","rte") and name is None: name=next((c.text for c in e if tag(c)=="name" and c.text),None)
    for kind in("trkpt","rtept"):
        for e in r.iter():
            if tag(e)==kind:
                h=next((c.text for c in e if tag(c)=="ele"),None); p.append((float(e.get("lat")),float(e.get("lon")),float(h) if h else np.nan))
        if p: break
    if len(p)<2: raise SystemExit(f"{f}: no route found")
    a=np.array(p); k=np.r_[True,(np.diff(a[:,:2],axis=0)!=0).any(1)]
    return (name or os.path.splitext(os.path.basename(f))[0]).strip()[:24],a[k]
def smooth(z,sigma):
    n=int(4*sigma+.5); k=np.exp(-.5*(np.arange(-n,n+1)/sigma)**2); return np.convolve(np.pad(z,n,mode="edge"),k/k.sum(),"valid")
def heights(M,la,lo):
    """Heights from the prepared maps, for routes without any."""
    z=np.full(len(la),np.nan)
    for m in M:
        x0,y0,dx,dy=m["origin"]; h=m["heights"]; i=np.rint((la-y0)/dy).astype(int); j=np.rint((lo-x0)/dx).astype(int)
        k=(i>=0)&(j>=0)&(i<h.shape[0])&(j<h.shape[1]); z[k]=h[i[k],j[k]]
    return z
def profile(D,z):
    """Climbs as (start, end, height gain, average %, steepest %), from a profile sampled every 10 m."""
    out=[]; n=len(z); i=0
    # turning points of the profile, ignoring wobbles below 8 m
    piv=[0]; lo=hi=0; up=None
    for j in range(1,n):
        if z[j]>z[hi]: hi=j
        if z[j]<z[lo]: lo=j
        if up is not False and z[hi]-z[j]>8: piv.append(hi); up=False; lo=j; hi=j
        elif up is not True and z[j]-z[lo]>8: piv.append(lo); up=True; hi=j; lo=j
    piv.append(n-1); g=np.gradient(smooth(z,3),10)*100
    for a,b in zip(piv,piv[1:]):
        if z[b]-z[a]<10: continue
        while b-a>10 and (z[a+10]-z[a])<2: a+=1        # leave out the flat start and end (under 2 %)
        while b-a>10 and (z[b]-z[b-10])<2: b-=1
        h=z[b]-z[a]; l=(b-a)*10
        if h>=10 and l and h/l>=.03: out.append((a*10,b*10,round(h),round(100*h/l),max(1,round(float(g[a:b+1].max())))))
    return out
def keep(X,tol):
    """Indexes of the points that a Douglas-Peucker simplification keeps."""
    k={0,len(X)-1}; st=[(0,len(X)-1)]
    while st:
        a,b=st.pop()
        if b-a<2: continue
        v=X[b]-X[a]; w=X[a+1:b]-X[a]; n=v@v; t=np.clip(w@v/n,0,1) if n else np.zeros(len(w))
        e=np.hypot(*(w-t[:,None]*v).T); i=int(e.argmax())
        if e[i]>tol: i+=a+1; k.add(i); st+=[(a,i),(i,b)]
    return sorted(k)
def prepare(f,M,tol):
    name,a=read(f); la,lo,z=a.T; s=np.sin(np.radians(la))
    X=np.c_[(lo/360+.5)*WORLD,(.5-np.log((1+s)/(1-s))/(4*math.pi))*WORLD]; m=40075016.7/WORLD*np.cos(np.radians(la.mean()))
    d=np.r_[0,np.cumsum(np.hypot(*np.diff(X,axis=0).T))*m]; src="GPX"
    if np.isnan(z).mean()>.2:
        h=np.arange(0,d[-1],20); t=h; z=np.nan_to_num(heights(M,np.interp(t,d,la),np.interp(t,d,lo)),nan=0.); src="map data" if z.any() else "missing"
    else: h=d[~np.isnan(z)]; z=z[~np.isnan(z)]
    T=np.arange(0,d[-1]+10,10); Z=smooth(np.interp(T,h,z),4 if src=="GPX" else 9)
    dz=[0.]; ref=Z[0]                                      # climb so far, ignoring wobbles below 3 m
    for v in Z[1:]:
        if v-ref>=3: dz.append(dz[-1]+v-ref); ref=v
        else: dz.append(dz[-1]); ref=min(ref,v)
    up=np.array(dz)
    # turns: change of direction measured 20 m before and after, at path junctions
    t=np.arange(0,d[-1],4.); P=np.c_[np.interp(t,d,X[:,0]),np.interp(t,d,X[:,1])]; k=5; turns=[]
    if len(t)>2*k+1:
        A=P[k:-k]-P[:-2*k]; C=P[2*k:]-P[k:-k]; ang=np.degrees(np.arctan2(A[:,0]*C[:,1]-A[:,1]*C[:,0],(A*C).sum(1)))
        q=np.cos(np.radians(la.mean())); J=[m["junctions"] for m in M]; J=np.concatenate(J).astype(float) if J else np.zeros((0,2))
        J=J[(J[:,0]>lo.min()-.001)&(J[:,0]<lo.max()+.001)&(J[:,1]>la.min()-.001)&(J[:,1]<la.max()+.001)]
        i=0
        while i<len(ang):
            if abs(ang[i])<35: i+=1; continue
            j=i
            while j+1<len(ang) and abs(ang[j+1])>=35 and ang[j+1]*ang[i]>0: j+=1
            b=i+int(np.argmax(abs(ang[i:j+1]))); at=t[b+k]
            u,v=np.interp(at,d,lo),np.interp(at,d,la)
            if not len(J): ok=abs(ang[b])>=60          # no map here: only clear turns
            else: ok=(((J[:,0]-u)*q)**2+(J[:,1]-v)**2).min()*111320**2<18**2
            if ok and not(turns and at-turns[-2]<25): turns+=[int(at),int(round(ang[b]))]
            i=j+1
    gap=max(60,d[-1]/3900)
    while True:                                           # thin out the points, but keep one at least every 60 m (more on very long routes)
        g=keep(X,tol/m); D=[d[0]]
        for v in d[g[1:]]: n=math.ceil((v-D[-1])/gap-1e-9); a0=D[-1]; D+=[a0+(v-a0)*(i+1)/n for i in range(n)]
        D=np.unique(np.round(D,1))
        if len(D)<=4000: break
        tol*=1.4
    x=np.interp(D,d,X[:,0]); y=np.interp(D,d,X[:,1]); x0,y0=int(x.min()),int(y.min()); sc=max(1,math.ceil(max(x.max()-x0,y.max()-y0)/65535))
    du=max(2,math.ceil(D[-1]/65000))
    b=b"".join(struct.pack("<HHHhH",int((u-x0)/sc),int((v-y0)/sc),int(w/du),int(round(h)),int(round(c))) for u,v,w,h,c in zip(x,y,D,np.interp(D,T,Z),np.interp(D,T,up)))
    cl=profile(T,Z); r=dict(name=name,x0=x0,y0=y0,s=sc,u=du,length=int(D[-1]),up=int(up[-1]),climbs=[v for c in cl for v in c],turns=turns,points=base64.b64encode(b).decode())
    print(f"{name}: {D[-1]/1000:.1f} km, +{up[-1]:.0f} m, {len(D)} points, {len(turns)//2} turns, {len(cl)} climbs, heights from {src}")
    for c in cl: print("   climb at %.1f km: %d m long, +%d m, %d %% (max %d %%)"%(c[0]/1000,c[1]-c[0],c[2],c[3],c[4]))
    return r
def main():
    a=argparse.ArgumentParser(); a.add_argument("gpx",nargs="*"); a.add_argument("--off",action="store_true",help="do not select a route at first"); a.add_argument("--data",default="data"); a.add_argument("--app",default="app"); o=a.parse_args()
    M=[np.load(f) for f in sorted(glob.glob(o.data+"/*.npz"))]
    R=o.app+"/resources-route"; shutil.rmtree(R,ignore_errors=True); os.makedirs(R); x=["<resources>"]; names=[]
    for i,f in enumerate(o.gpx):
        r=prepare(f,M,1.5); names.append(r["name"]); json.dump(r,open(f"{R}/route{i}.json","w")); x.append(f'<jsonData id="route{i}" filename="route{i}.json"/>')
    open(R+"/route.xml","w").write("\n".join(x+["</resources>"])); S=o.app+"/source-route"; os.makedirs(S,exist_ok=True); q=lambda s: json.dumps(s,ensure_ascii=False)
    open(S+"/RouteList.mc","w").write("// Generated by tools/gpx.py\nimport Toybox.Lang;\nconst ROUTES_VERSION = "+str(zlib.crc32(repr(names).encode())&0x7fffffff)+"; // changes with the list, so that a new route is selected\nconst FIRST_ROUTE = "+str(-1 if o.off or not names else 0)+";\nfunction routeIds() as Array<ResourceId> {\n    return ["+", ".join(f"Rez.JsonData.route{i}" for i in range(len(names)))+"] as Array<ResourceId>;\n}\nfunction routeNames() as Array<String> {\n    return ["+", ".join(map(q,names))+"] as Array<String>;\n}\n")
if __name__=="__main__": main()
