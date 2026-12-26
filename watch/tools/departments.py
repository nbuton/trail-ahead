"""Lists every French department with a point inside, from Overture, in work/departments.json: python3 tools/departments.py"""
import fetch,os,shapely,json,pyarrow.dataset as ds,pyarrow.fs as fs
s3=fs.S3FileSystem(anonymous=True,region="us-west-2",**({"proxy_options":os.environ["HTTPS_PROXY"]} if os.environ.get("HTTPS_PROXY") else {})); rel=fetch.latest()
t=ds.dataset(f"{fetch.B}/release/{rel}/theme=divisions/type=division_area",filesystem=s3,format="parquet")
f=(ds.field("country")=="FR")&(ds.field("subtype")=="county")&fetch.bbox_f((-6,41,10,52))
t=t.to_table(columns=["names","region","geometry"],filter=f).to_pylist(); o={}
for r in t:
    g=shapely.from_wkb(r["geometry"]); n=r["names"]["primary"]
    if n not in o or g.area>o[n][0]: p=g.representative_point(); o[n]=(g.area,p.y,p.x,r["region"],g.bounds)
os.makedirs("work",exist_ok=True); json.dump(o,open("work/departments.json","w"),ensure_ascii=False); print(rel,len(o)); print(sorted(o))
