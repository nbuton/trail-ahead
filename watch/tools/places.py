"""Lists the towns and villages of a country for the search in the phone app: python3 tools/places.py CODE

Writes work/whole/CODE/places.json: name, latitude and longitude, the largest first. tools/countries.py takes it along."""
import json, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import fetch, pyarrow.dataset as ds, pyarrow.fs as fs, shapely
OVERSEAS = "GP MQ GF RE YT MF BL PM NC PF WF".split()       # with the French names, and the communes, which are often called like their island
code = sys.argv[1]; p = os.environ.get("HTTPS_PROXY"); s3 = fs.S3FileSystem(anonymous=True, region="us-west-2", **({"proxy_options": p} if p else {}))
t = ds.dataset(f"{fetch.B}/release/{fetch.latest()}/theme=divisions/type=division", filesystem=s3, format="parquet").to_table(
    columns=["names", "class", "population", "geometry"], filter=(ds.field("country") == code) & ds.field("subtype").isin(["locality", "county"] if code in OVERSEAS else ["locality"]))
rows = []
for x in t.to_pylist():
    names = x["names"] or {}; french = dict(names.get("common") or []).get("fr") if code in OVERSEAS else None
    n = (french or names.get("primary") or "").replace("\u02bb", "")       # nobody types the sign in the names of Polynesia
    if n and x["class"] != "hamlet": g = shapely.from_wkb(x["geometry"]).centroid; rows.append((-(x["population"] or 0), n, round(g.y, 4), round(g.x, 4)))
rows = sorted({(r[1], round(2 * r[2]), round(2 * r[3])): r for r in sorted(rows, reverse=True)}.values()) if code in OVERSEAS else sorted(rows); os.makedirs(f"work/whole/{code}", exist_ok=True)
json.dump([r[1:] for r in rows], open(f"work/whole/{code}/places.json", "w"), ensure_ascii=False, separators=(",", ":")); print(code, len(rows), rows[:3])
