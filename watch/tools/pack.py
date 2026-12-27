"""Pack one department into Connect IQ resources, or with --out into a file for the phone app.

The map has three levels of detail. Each level is cut into square cells; the cells are stored
in Morton order in blocks, one block per resource, so the watch only holds one block at a time.

block:   u16 cell count, then per cell u32 key + u16 offset, then the cells, then 4 zero bytes
cell:    u16 length, then features in drawing order, compressed as described in codec.py, then the labels
         (points are 0..510; 510 spans the cell)
label:   u8 kind (>= LABEL), u8 n, then n bytes: u8 x, u8 y (0..255 spans the cell), UTF-8 text

file for the phone app: u32 length of the header (all numbers big-endian), the header (JSON: name, levels and center as in
index.json, sizes of the blocks), then the blocks. The .geo file beside it holds junctions and heights.
"""
import argparse, base64, collections, glob, json, math, os, shutil, struct, time
from multiprocessing import Pool
import numpy as np, shapely, pyarrow.parquet as pq
from shapely.geometry import box
import codec, style
WORLD=1<<25                       # one map unit is 0.78 m at 49 degrees north
LEVELS=[dict(cell=10),dict(cell=12),dict(cell=13)]; GRID=510
SMOOTH=[1.0,2.0,.8]     # simplification of areas, contour lines and other lines, in steps of the cell
KINDS="town industry grass scrub forest sand wetland water contour index stream river rail foot path track service minor tertiary secondary primary motorway".split()
K={n:i for i,n in enumerate(KINDS)}; POLY=K["water"]          # kinds up to POLY are filled areas
LABEL=100; L_TOWN,L_VILLAGE,L_HAMLET,L_PEAK,L_WATER,L_WOOD,L_ROAD,L_HEIGHT=range(LABEL,LABEL+8)
ROAD=dict(path="path",footway="foot",bridleway="path",steps="foot",cycleway="path",track="track",service="service",
 pedestrian="service",living_street="minor",residential="minor",unclassified="minor",tertiary="tertiary",
 secondary="secondary",primary="primary",trunk="motorway",motorway="motorway")
SKIP={"driveway","parking_aisle","sidewalk","crosswalk","alley","drive_through","cycle_crossing"}
LAND=dict(forest="forest",shrub="scrub",grass="grass",wetland="wetland",sand="sand",rock="sand")
USE=dict(residential="town",developed="industry",park="grass",golf="grass",recreation="grass",cemetery="grass")
USEC=dict(meadow="grass",grass="grass",allotments="grass",orchard="scrub",vineyard="scrub",farmyard="town",military=None,quarry="sand",village_green="grass")
def project(g):
    def f(a):
        s=np.sin(np.radians(a[:,1])); return np.c_[(a[:,0]/360+.5)*WORLD,(.5-np.log((1+s)/(1-s))/(4*math.pi))*WORLD]
    return shapely.transform(g,f)
def table(d,n,B):
    t=pq.read_table(f"{d}/{n}.parquet"); g=shapely.from_wkb(t["geometry"].to_numpy(zero_copy_only=False)); m=shapely.intersects(B,g)
    r=t.drop(["geometry"]).filter(m).to_pylist(); g=g[m]
    # cut areas at the border, where they would cover the roads of the next department, and lines a little behind it
    ty=shapely.get_type_id(g); W=B.buffer(.0005); shapely.prepare(W)
    for c,E in((np.isin(ty,(3,6)),B),(np.isin(ty,(1,5)),W)):
        c[c]=~shapely.contains(E,g[c]); g[c]=shapely.intersection(shapely.make_valid(g[c]),E)
    for i in np.flatnonzero(shapely.get_type_id(g)==7): g[i]=shapely.union_all([p for p in shapely.get_parts(g[i]) if shapely.get_type_id(p)==3])
    k=~shapely.is_empty(g); g=g[k]; r=[a for a,q in zip(r,k) if q]; return r,project(g),shapely.get_type_id(g)
PLAIN=str.maketrans("\u02bb\u02bc\u2019\u0268\u0197\u1e37\u1e36","'''iIlL")      # letters that the font of the watch lacks, or that look the same
def name(r): return ((r.get("names") or {}).get("primary") or "").translate(PLAIN).strip()
def contours(d,B,step):
    import rasterio, rasterio.merge, contourpy
    from scipy.ndimage import gaussian_filter
    fs=[rasterio.open(f) for f in sorted(glob.glob(d+"/*.tif"))]; b=B.bounds
    z,T=rasterio.merge.merge(fs,bounds=(b[0]-.01,b[1]-.01,b[2]+.01,b[3]+.01)); z=gaussian_filter(z[0].astype("f4"),1.6)
    xs=T.c+T.a*(np.arange(z.shape[1])+.5); ys=T.f+T.e*(np.arange(z.shape[0])+.5)
    if not step: step=10 if np.percentile(z,99)-np.percentile(z,1)<700 else 20
    c=contourpy.contour_generator(xs,ys,z,name="threaded",thread_count=4,chunk_count=16); out=[]
    for h in range(int(z.min()//step+1)*step,int(z.max())+1,step):
        ls=c.lines(float(h)); ls=[l for q in ls for l in (q if isinstance(q,list) else [q])] if ls else []
        ls=shapely.get_parts(shapely.line_merge(shapely.multilinestrings([shapely.linestrings(l) for l in ls if len(l)>1]))) if ls else []
        out+=[(h,l) for l in ls if shapely.length(l)>.012]
    g=np.array([l for _,l in out],dtype=object); m=shapely.intersects(B,g); h=np.array([h for h,_ in out])
    return h[m],project(shapely.intersection(g[m],B.buffer(.002))),step
def load(d,contour):
    B=shapely.from_wkb(open(d+"/boundary.wkb","rb").read()); shapely.prepare(B)
    F=[]; T=[]          # (kind, geometry, first level, last level) and (label kind, x, y, text, levels)
    def label(k,g,s,lv):
        s=s if len(s)<=24 else s[:23]+"."
        p=shapely.point_on_surface(g) if shapely.get_type_id(g)>1 else (g if shapely.get_type_id(g)==0 else shapely.line_interpolate_point(g,.5,normalized=True))
        if s: T.append((k,p.x,p.y,s,lv))
    r,g,ty=table(d,"segment",B); refs={}
    for a,ge in zip(r,g):
        if a["subtype"]=="rail":
            if a["class"]=="standard_gauge": F.append((K["rail"],ge,(0,2)))
        elif a["subtype"]=="road" and a["subclass"] not in SKIP:
            k=ROAD.get(a["class"]); 
            if not k: continue
            F.append((K[k],ge,(0,0) if k in("service","foot") else (0,1) if k in("path","track","minor") else (0,2)))
            for q in a["routes"] or []:
                ref=(q.get("ref") or "").replace(" ","")
                if ref and ref[0] in "ADN" and len(ref)<8 and K[k]>=K["tertiary"]:
                    p=shapely.line_interpolate_point(ge,.5,normalized=True)
                    for L,grid in((0,2200),(1,7000),(2,18000)):
                        if L==2 and K[k]<K["primary"]: continue
                        c=(L,ref,int(p.x//grid),int(p.y//grid)); e=max(abs(p.x%grid-grid/2),abs(p.y%grid-grid/2))
                        if c not in refs or refs[c][0]>e: refs[c]=(e,p.x,p.y)
    for (L,ref,_,_),(_,x,y) in refs.items(): T.append((L_ROAD,x,y,ref,(L,L)))
    r,g,ty=table(d,"water",B)
    for a,ge,t in zip(r,g,ty):
        s,c=a["subtype"],a["class"]
        if t in(3,6):
            if s in("river","lake","reservoir","water","canal","pond") and c not in("wastewater","basin"):
                F.append((K["water"],ge,(0,2)))
                if s!="river" and shapely.area(ge)>60000: label(L_WATER,ge,name(a),(0,1))
        elif t in(1,5):
            if s=="river" or c=="canal": F.append((K["river"],ge,(0,2)))
            elif c=="stream": F.append((K["stream"],ge,(0,1)))
    for n in("land","land_use"):
        r,g,ty=table(d,n,B)
        for a,ge,t in zip(r,g,ty):
            s,c=a["subtype"],a["class"]
            if c=="peak":
                e=a["elevation"]; label(L_PEAK,ge,(name(a)+(f" {e}" if e else "")).strip(),(0,1))
            if t not in(3,6): continue
            k=LAND.get(s) if n=="land" else USEC.get(c,USE.get(s))
            if k: F.append((K[k],ge,(0,2) if k in("forest","town","industry") else (0,1)))
            if k=="forest" and shapely.area(ge)>1.5e6: label(L_WOOD,ge,name(a),(0,1))
    r,g,ty=table(d,"division",B)
    for a,ge in zip(r,g):
        if a["subtype"]!="locality": continue
        p=a["population"] or 0; k={"city":L_TOWN,"town":L_TOWN,"village":L_VILLAGE,"hamlet":L_HAMLET}.get(a["class"])
        if k: label(k,ge,name(a),(0,2) if k==L_TOWN or p>1500 else (0,1) if k==L_VILLAGE else (0,0))
    h,g,step=contours(d,B,contour)
    for z,ge in zip(h,g):
        i=z%(5*step)==0; F.append((K["index" if i else "contour"],ge,(0,1) if i else (0,0)))
        if i:
            for p in shapely.get_parts(ge):
                n=int(shapely.length(p)//4500)
                for j in range(n): q=shapely.line_interpolate_point(p,(j+.5)/n,normalized=True); T.append((L_HEIGHT,q.x,q.y,str(z),(0,0)))
    print("features",len(F),"labels",len(T),"contour step",step,flush=True); return F,T
def polys(g,depth=0):
    """Polygons without holes and with at most 62 points, which is what the watch can fill."""
    for p in shapely.get_parts(g):
        t=shapely.get_type_id(p)
        if t>3: yield from polys(p,depth); continue
        if t!=3 or p.area<=0: continue
        if not p.interiors and len(p.exterior.coords)<=62: yield p; continue
        x0,y0,x1,y1=p.bounds
        if depth>9: yield shapely.Polygon(shapely.get_coordinates(p.exterior)[::max(1,len(p.exterior.coords)//60)]); continue
        if p.interiors: c=p.interiors[0].centroid; v=x1-x0>y1-y0; m=c.x if v else c.y
        else: v=x1-x0>y1-y0; m=(x0+x1)/2 if v else (y0+y1)/2
        for q in((box(x0,y0,m,y1),box(m,y0,x1,y1)) if v else (box(x0,y0,x1,m),box(x0,m,x1,y1))):
            yield from polys(shapely.intersection(p,q),depth+1)
def in_cells(g,cb):
    """Cuts shapes along the cells they touch; returns the parts with their columns and rows, in the order of the shapes. Halving keeps a large
    forest from being cut whole for each cell. All shapes are halved together, as one call per shape spends most of its time in Python."""
    g=np.asarray(g,dtype=object); order=np.arange(len(g),dtype=float); half=.5; r=np.tile(np.array([0,1<<25,0,1<<25]),(len(g),1)); done=[]
    while len(g):
        b=shapely.bounds(g); t=b.astype(np.int64)>>cb
        r=np.stack([np.maximum(r[:,0],t[:,0]),np.minimum(r[:,1],t[:,2]),np.maximum(r[:,2],t[:,1]),np.minimum(r[:,3],t[:,3])],1)
        w,h=r[:,1]-r[:,0],r[:,3]-r[:,2]; one=(w<=0)&(h<=0); done.append((g[one],r[one,0],r[one,2],order[one]))
        g,b,r,order,v=g[~one],b[~one],r[~one],order[~one],(w>=h)[~one]
        if not len(g): break
        m=np.where(v,r[:,0]+r[:,1]+1,r[:,2]+r[:,3]+1)//2; edge=m<<cb; x0,y0,x1,y1=(b+[-1,-1,1,1]).T
        first=shapely.box(x0,y0,np.where(v,edge,x1),np.where(v,y1,edge)); second=shapely.box(np.where(v,edge,x0),np.where(v,y0,edge),x1,y1)
        r1,r2=r.copy(),r.copy(); r1[v,1]=m[v]-1; r1[~v,3]=m[~v]-1; r2[v,0]=m[v]; r2[~v,2]=m[~v]
        g=np.concatenate([clip(g,first),clip(g,second)]); r=np.concatenate([r1,r2]); order=np.concatenate([order,order+half]); half/=2
        ok=~shapely.is_empty(g); g,r,order=g[ok],r[ok],order[ok]
    g,x,y,order=(np.concatenate(q) for q in zip(*done)); i=np.argsort(order,kind="stable"); return g[i],x[i],y[i]
def clip(g,sides):
    try: return shapely.intersection(g,sides)
    except shapely.errors.GEOSException: pass
    out=np.empty(len(g),dtype=object)
    for i,(a,b) in enumerate(zip(g,sides)):
        try: out[i]=shapely.intersection(a,b)
        except shapely.errors.GEOSException: out[i]=shapely.intersection(shapely.make_valid(a),b)
    return out
def cut(job):
    """Cut some features of one kind into cells; returns (cell, kind, points)."""
    L,k,gs=job; cb=LEVELS[L]["cell"]; st=(1<<cb)/GRID; g,cx,cy=in_cells(gs,cb); area=k<=POLY
    while True:
        g,i=shapely.get_parts(g,return_index=True); cx,cy=cx[i],cy[i]; t=shapely.get_type_id(g)
        if not (t>3).any(): break
    ok=(t==3)&(shapely.area(g)>0) if area else t==1; g,cx,cy=g[ok],cx[ok],cy[ok]
    if area:
        hard=(shapely.get_num_interior_rings(g)>0)|(shapely.get_num_coordinates(g)>62)
        if hard.any():
            q=[list(polys(p)) if h else [p] for p,h in zip(g,hard)]; i=np.repeat(np.arange(len(g)),[len(p) for p in q])
            g=np.array([p for l in q for p in l],dtype=object); cx,cy=cx[i],cy[i]
    if not len(g): return []
    a,i=shapely.get_coordinates(g,return_index=True)
    if area: ok=np.r_[i[1:]==i[:-1],False]; a,i=a[ok],i[ok]       # without the closing point
    u=np.clip(np.rint((a-np.stack([cx<<cb,cy<<cb],1)[i])/st),0,GRID).astype(int)
    ok=np.r_[True,(i[1:]!=i[:-1])|(u[1:]!=u[:-1]).any(1)]; u,i=u[ok],i[ok]
    n=np.bincount(i,minlength=len(g)); end=np.cumsum(n); start=end-n; good=n>=(3 if area else 2)
    if area:
        nx=np.arange(1,len(u)+1); nx[end[n>0]-1]=start[n>0]; w=u[nx]
        good&=np.abs(np.bincount(i,u[:,0]*w[:,1]-u[:,1]*w[:,0],minlength=len(g)))/2>=6
    out=[]; flat=u.ravel().tolist()
    for x,y,s,e in zip(cx[good].tolist(),cy[good].tolist(),start[good].tolist(),end[good].tolist()):
        while s<e-1: out.append(((x,y),k,flat[2*s:2*min(s+255,e)])); s+=254
    return out
def join(g,r):
    """Joins areas less than 2r apart. It works square by square, as one large forest at once takes several times as long."""
    S=1<<14; b=shapely.total_bounds(g); tree=shapely.STRtree(g); out=[]
    for x in range(int(b[0])//S,int(b[2])//S+1):
        for y in range(int(b[1])//S,int(b[3])//S+1):
            q=(x*S-3*r,y*S-3*r,(x+1)*S+3*r,(y+1)*S+3*r); h=shapely.clip_by_rect(g[tree.query(box(*q))],*q); h=shapely.make_valid(h[~shapely.is_empty(h)])
            if not len(h): continue
            h=shapely.get_parts(shapely.disjoint_subset_union_all(shapely.buffer(h,r,quad_segs=1)))
            out.append(shapely.clip_by_rect(shapely.buffer(h,-r,quad_segs=1),x*S,y*S,(x+1)*S,(y+1)*S))
    return shapely.get_parts(np.concatenate(out))
def level_jobs(F,L):
    st=(1<<LEVELS[L]["cell"])/GRID; by=collections.defaultdict(list)
    for k,g,lv in F:
        if lv[0]<=L<=lv[1]: by[k].append(g)
    jobs=[]
    for k,g in by.items():
        g=np.array(g,dtype=object)
        if k<=POLY:
            g=shapely.make_valid(g)
            if L: # join neighbouring areas, then drop small ones and small clearings
                g=join(g,st*(1 if L==1 else 1.5))
                g=np.array([shapely.Polygon(p.exterior,[i for i in p.interiors if shapely.Polygon(i).area>(9*st)**2]) for p in shapely.get_parts(g) if shapely.get_type_id(p)==3],dtype=object)
            g=g[shapely.area(g)>((4 if L==0 else 6)*st)**2]
        elif L:
            g=shapely.get_parts(shapely.line_merge(shapely.multilinestrings(shapely.get_parts(g))))
            if L==1 and k in(K["path"],K["track"],K["minor"]): g=g[shapely.length(g)>14*st]
        g=shapely.simplify(g,st*(SMOOTH[0] if k<=POLY else SMOOTH[1] if k in(K['contour'],K['index']) else SMOOTH[2])); g=g[~shapely.is_empty(g)]
        if k<=POLY: bad=~shapely.is_valid(g); g[bad]=shapely.make_valid(g[bad])
        jobs+=[(L,k,g[i:i+800]) for i in range(0,len(g),800)]
    return jobs
def morton(x,y):
    r=0
    for i in range(16): r|=(x>>i&1)<<2*i|(y>>i&1)<<2*i+1
    return r
def blocks(cells,maxb):
    ox,oy=min(c[0] for c in cells),min(c[1] for c in cells)
    it=sorted((morton(x-ox,y-oy),b) for (x,y),b in cells.items()); out=[]; cur=[]; n=6
    def flush():
        off=2+6*len(cur); h=len(cur).to_bytes(2,"little"); body=b""
        for k,b in cur: h+=k.to_bytes(4,"little")+(off+len(body)).to_bytes(2,"little"); body+=len(b).to_bytes(2,"little")+b
        out.append((cur[0][0],h+body+bytes(4)))
    for k,b in it:
        if cur and n+8+len(b)>maxb: flush(); cur=[]; n=6
        cur.append((k,b)); n+=8+len(b)
    flush(); assert max(len(b) for _,b in out)<65536
    return (ox,oy),out
def route_data(d,step):
    """What preparing a route needs: path junctions, and heights every `step` samples of 30 m."""
    import rasterio, rasterio.merge
    B=shapely.from_wkb(open(d+"/boundary.wkb","rb").read()); b=B.bounds
    z,T=rasterio.merge.merge([rasterio.open(f) for f in sorted(glob.glob(d+"/*.tif"))],bounds=(b[0]-.02,b[1]-.02,b[2]+.02,b[3]+.02)); z=z[0]
    w=step; z=z[:z.shape[0]//w*w,:z.shape[1]//w*w]; z=z.reshape(z.shape[0]//w,w,-1,w).mean((1,3)); e=w/2
    c=collections.Counter()
    for l in shapely.from_wkb(pq.read_table(d+"/segment.parquet",columns=["geometry"])["geometry"].to_numpy(zero_copy_only=False)):
        q=np.round(shapely.get_coordinates(l),6).tolist()
        for i,v in enumerate(q): c[tuple(v)]+=1 if i in(0,len(q)-1) else 2
    j=np.array([v for v,n in c.items() if n>=3],dtype="f4").reshape(-1,2); j=j[np.lexsort((j[:,0],j[:,1]))]
    return dict(junctions=j,heights=np.rint(z).astype("i2"),origin=np.array([T.c+e*T.a,T.f+e*T.e,w*T.a,w*T.e]))
def encode(job): c,fs,labels,ts=job; return c,codec.encode(fs,labels,ts)
def save(o,idx,bl):
    h=json.dumps(dict(idx,name=o.name,sizes=[len(b) for b in bl]),separators=(",",":"),ensure_ascii=False).encode()
    os.makedirs(os.path.dirname(o.out) or ".",exist_ok=True)
    with open(o.out,"wb") as f: f.write(len(h).to_bytes(4,"big")+h+b"".join(bl))
    d=route_data(f"{o.data}/{o.name}",4)
    with open(os.path.splitext(o.out)[0]+".geo","wb") as f:
        f.write(struct.pack(">3i4d",len(d["junctions"]),*d["heights"].shape,*d["origin"])+d["junctions"].astype(">f4").tobytes()+d["heights"].astype(">i2").tobytes())
def main():
    a=argparse.ArgumentParser(); a.add_argument("--name",required=True); a.add_argument("--data",default="work")
    a.add_argument("--center",required=True,help="lat,lon shown before the GPS fix")
    a.add_argument("--contour",type=int,default=0,help="height between contour lines in metres; 0 chooses")
    a.add_argument("--app",default="app"); a.add_argument("--max-block",type=int,default=11000); a.add_argument("--max-blocks",type=int,default=9999)
    a.add_argument("--out",help="write a file for the phone app, such as maps/02.map")
    a.add_argument("--train",action="store_true",help="first make new codes for the steps between points, from this department")
    o=a.parse_args()
    t0=time.time(); F,T=load(f"{o.data}/{o.name}",o.contour); print("loaded",round(time.time()-t0),"s",flush=True); lb=[]; levels=[]
    with Pool(4) as pool:
        for L in range(len(LEVELS)):
            cells=collections.defaultdict(list); labels=collections.defaultdict(list); cb=LEVELS[L]["cell"]; st=(1<<cb)/255
            for r in pool.imap_unordered(cut,level_jobs(F,L)):
                for c,k,w in r: cells[c].append((k,w))
            for k,x,y,s,lv in T:
                if lv[0]<=L<=lv[1]:
                    c=(int(x)>>cb,int(y)>>cb); u=s.encode()
                    labels[c].append(bytes([k,len(u)+2,int((x-(c[0]<<cb))/st),int((y-(c[1]<<cb))/st)])+u)
            levels.append([(c,sorted(cells[c],key=lambda f:f[0]),b"".join(sorted(labels[c],key=lambda b:b[0]))) for c in sorted(set(cells)|set(labels))])
        if o.train: codec.train(fs for l in levels for _,fs,_ in l)
        ts=codec.load()
        for _,fs,tx in levels[1][::40]: assert codec.decode(codec.encode(fs,tx,ts),ts)==(fs,tx)
        for L,l in enumerate(levels):
            cells=dict(pool.imap_unordered(encode,[(*q,ts) for q in l],chunksize=16)); lb.append(blocks(cells,o.max_block))
            print("level",L,"cells",len(cells),"blocks",len(lb[L][1]),"kB",round(sum(map(len,cells.values()))/1e3),"largest cell",max(map(len,cells.values())),round(time.time()-t0),"s",flush=True)
    bl=[b for _,l in lb for b in l]; print("blocks",len(bl),"MB",round(sum(len(b) for _,b in bl)/1e6,2))
    if len(bl)>o.max_blocks: raise SystemExit("too many blocks: raise --max-block")
    la,lo=map(float,o.center.split(',')); c=project(np.array([shapely.Point(lo,la)],dtype=object))[0]
    idx={"levels":[{"cell":LEVELS[L]["cell"],"ox":lb[L][0][0],"oy":lb[L][0][1],"first":[k for k,_ in lb[L][1]]} for L in range(len(LEVELS))],"center":[int(c.x),int(c.y)]}
    if o.out: return save(o,idx,[b for _,b in bl])
    os.makedirs("data",exist_ok=True); np.savez_compressed(f"data/{o.name}.npz",**route_data(f"{o.data}/{o.name}",2))
    R=o.app+"/resources-map"; shutil.rmtree(R,ignore_errors=True); os.makedirs(R)
    x=["<resources>",'<string id="MapName">%s</string>'%o.name,'<jsonData id="MapIndex" filename="index.json"/>']
    for i,(_,b) in enumerate(bl):
        open(f"{R}/b{i}.json","w").write(json.dumps([base64.b64encode(b).decode()])); x.append(f'<jsonData id="b{i}" filename="b{i}.json"/>')
    json.dump(codec.watch_tables(),open(R+"/steps.json","w")); x.append('<jsonData id="Steps" filename="steps.json"/>')
    json.dump(idx,open(R+"/index.json","w")); open(R+"/map.xml","w").write("\n".join(x+["</resources>"]))
    S=o.app+"/source-map"; os.makedirs(S,exist_ok=True)
    open(S+"/MapBlocks.mc","w").write("// Generated by tools/pack.py\nimport Toybox.Lang;\nfunction mapBlockIds() as Array<ResourceId> {\n    return [\n"+",\n".join(f"        Rez.JsonData.b{i}" for i in range(len(bl)))+"\n    ] as Array<ResourceId>;\n}\n")
    open(S+"/MapStyle.mc","w").write(style.monkeyc(KINDS,POLY))
if __name__=="__main__": main()
