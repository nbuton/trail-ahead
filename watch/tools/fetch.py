"""Download the map and elevation data for one French department (OpenStreetMap via Overture, Copernicus DEM)."""
import argparse, math, os, re, urllib.request, urllib.error
from concurrent.futures import ThreadPoolExecutor
import pyarrow.dataset as ds, pyarrow.parquet as pq, pyarrow.fs as fs
import shapely
B="overturemaps-us-west-2"
LAYERS=[("transportation","segment",["subtype","class","subclass","routes","geometry"]),
 ("base","water",["subtype","class","names","geometry"]),("base","land",["subtype","class","names","elevation","geometry"]),
 ("base","land_use",["subtype","class","names","geometry"]),("divisions","division",["subtype","class","names","population","geometry"])]
def latest():
    x=urllib.request.urlopen(f"https://{B}.s3.amazonaws.com/?list-type=2&delimiter=/&prefix=release/").read().decode()
    return sorted(set(re.findall(r"release/(\d[^/<]*)/",x)))[-1]
def bbox_f(b):
    F=lambda k: ds.field("bbox",k)
    return (F("xmin")<b[2])&(F("xmax")>b[0])&(F("ymin")<b[3])&(F("ymax")>b[1])
def main():
    a=argparse.ArgumentParser(); a.add_argument("--name",required=True)
    a.add_argument("--near",required=True,help="lat,lon inside the department"); a.add_argument("--out",default="work")
    a.add_argument("--boundary",help="a WKB file with the area, instead of a department"); o=a.parse_args()
    p=os.environ.get("HTTPS_PROXY")
    s3=fs.S3FileSystem(anonymous=True,region="us-west-2",**({"proxy_options":p} if p else {}))
    rel=latest(); print("release",rel)
    D=lambda t,k: ds.dataset(f"{B}/release/{rel}/theme={t}/type={k}",filesystem=s3,format="parquet")
    if o.boundary: g=shapely.from_wkb(open(o.boundary,"rb").read())
    else:
        la,lo=map(float,o.near.split(","))
        t=D("divisions","division_area").to_table(columns=["names","subtype","geometry"],filter=bbox_f((lo,la,lo,la))&(ds.field("country")=="FR"))
        g=[shapely.from_wkb(r["geometry"]) for r in t.to_pylist() if r["subtype"]=="county" and (r["names"] or {}).get("primary")==o.name]
        if not g: raise SystemExit(f"{o.name} was not found at {o.near}")
        g=max(g,key=lambda g:g.area)
    out=f"{o.out}/{o.name}"; os.makedirs(out,exist_ok=True)
    open(f"{out}/boundary.wkb","wb").write(shapely.to_wkb(g)); b=g.bounds; print("bounds",b)
    def layer(l):
        t=D(l[0],l[1]).to_table(columns=l[2],filter=bbox_f(b)); pq.write_table(t,f"{out}/{l[1]}.parquet"); return f"{l[1]} {t.num_rows}"
    def dem(c):
        n="Copernicus_DSM_COG_10_%s%02d_00_%s%03d_00_DEM"%("N" if c[0]>=0 else "S",abs(c[0]),"E" if c[1]>=0 else "W",abs(c[1]))
        f=f"{o.out}/dem/{n}.tif"      # shared by neighbouring departments
        os.makedirs(o.out+"/dem",exist_ok=True)
        if not os.path.exists(f):
            try: urllib.request.urlretrieve(f"https://copernicus-dem-30m.s3.amazonaws.com/{n}/{n}.tif",f"{f}.{os.getpid()}"); os.replace(f"{f}.{os.getpid()}",f)
            except urllib.error.HTTPError as e:
                if e.code==404: return n+" is all sea"
                raise
        if not os.path.exists(f"{out}/{n}.tif"): os.link(f,f"{out}/{n}.tif")
        return n
    tiles=[(y,x) for y in range(math.floor(b[1]),math.floor(b[3])+1) for x in range(math.floor(b[0]),math.floor(b[2])+1)]
    with ThreadPoolExecutor(5) as ex:
        for r in list(ex.map(layer,LAYERS))+list(ex.map(dem,tiles)): print(r)
if __name__=="__main__": main()
