"""Lists the towns and villages of a country for the search in the phone app: python3 tools/places.py CODE

Writes work/whole/CODE/places.json: name, latitude and longitude, the largest first. tools/countries.py takes it along."""
import json, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import fetch, pyarrow.dataset as ds, pyarrow.fs as fs, shapely
code = sys.argv[1]; p = os.environ.get("HTTPS_PROXY"); s3 = fs.S3FileSystem(anonymous=True, region="us-west-2", **({"proxy_options": p} if p else {}))
t = ds.dataset(f"{fetch.B}/release/{fetch.latest()}/theme=divisions/type=division", filesystem=s3, format="parquet").to_table(
    columns=["names", "class", "population", "geometry"], filter=(ds.field("country") == code) & (ds.field("subtype") == "locality"))
rows = []
for x in t.to_pylist():
    n = (x["names"] or {}).get("primary")
    if n and x["class"] != "hamlet": g = shapely.from_wkb(x["geometry"]).centroid; rows.append((-(x["population"] or 0), n, round(g.y, 4), round(g.x, 4)))
rows.sort(); os.makedirs(f"work/whole/{code}", exist_ok=True)
json.dump([r[1:] for r in rows], open(f"work/whole/{code}/places.json", "w"), ensure_ascii=False, separators=(",", ":")); print(code, len(rows), rows[:3])
