"""Writes app/assets/places.txt, the towns and villages of France that can be searched without internet: python3 tools/places.py <folder of the
map tools> app/assets/maps/list.json app/assets/places.txt. One line each, the largest first: name, department, latitude, longitude."""
import json, os, sys
sys.path.insert(0, sys.argv[1])
import fetch, pyarrow.dataset as ds, pyarrow.fs as fs, shapely
p = os.environ.get("HTTPS_PROXY"); s3 = fs.S3FileSystem(anonymous=True, region="us-west-2", **({"proxy_options": p} if p else {}))
rel = fetch.latest(); D = lambda k: ds.dataset(f"{fetch.B}/release/{rel}/theme=divisions/type={k}", filesystem=s3, format="parquet")
france = (ds.field("country") == "FR") & fetch.bbox_f((-5.5, 41.2, 9.8, 51.3))
code = {a["name"]: a["code"] for a in json.load(open(sys.argv[2]))}
areas = {}
for x in D("division_area").to_table(columns=["names", "subtype", "geometry"], filter=france & (ds.field("subtype") == "county")).to_pylist():
    n = (x["names"] or {}).get("primary")
    if n in code: areas.setdefault(code[n], []).append(shapely.from_wkb(x["geometry"]))
print("departments without an area:", sorted(set(code.values()) - set(areas)))
flat = [(c, g) for c, l in areas.items() for g in l]; tree = shapely.STRtree([g for _, g in flat])
rows = []
for x in D("division").to_table(columns=["names", "class", "population", "geometry"], filter=france & (ds.field("subtype") == "locality")).to_pylist():
    n = (x["names"] or {}).get("primary")
    if not n or x["class"] == "hamlet": continue
    g = shapely.from_wkb(x["geometry"]).centroid; i = tree.query(g, predicate="within")
    if len(i): rows.append((-(x["population"] or 0), n.replace("\t", " "), flat[i[0]][0], round(g.y, 4), round(g.x, 4)))
rows.sort()
open(sys.argv[3], "w", encoding="utf-8").write("".join(f"{n}\t{c}\t{y}\t{x}\n" for _, n, c, y, x in rows)); print(len(rows), "places", rows[:3])
