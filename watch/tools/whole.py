"""Makes the maps of a whole country for the phone app: python3 tools/whole.py CODE seconds jobs [--plan]

The country is cut along a grid into pieces of about 6000 km2, small ones joined to a neighbour. Each becomes work/whole/CODE/<piece>.map
and .geo; then run tools/countries.py. A small piece without any path, such as a far reef, gets an empty .none instead. Safe to stop and start again: it goes on with the pieces that are missing, and says how many are left."""
import json, math, os, shutil, subprocess, sys, time
from concurrent.futures import ThreadPoolExecutor
import pyarrow.dataset as ds, pyarrow.fs as fs, pyarrow.parquet as pq, shapely
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import fetch
# one letter for each country, so that a piece has three characters: tools/countries.py makes its number from them
LETTER = {"BE": "B", "CH": "C", "DE": "D", "ES": "E", "IT": "I", "LU": "L",
          "GP": "A", "MQ": "M", "GF": "G", "RE": "R", "YT": "Y", "MF": "F", "BL": "H", "PM": "Q", "NC": "N", "PF": "P", "WF": "W"}
SMALL = 1500                            # km2, joined to a neighbour below this
WIDE = 2.2                              # degrees, the most a joined piece may span: islands can be far apart

def area(g): return g.area * math.cos(math.radians(g.centroid.y)) * 111.2 ** 2

def country(code):
    p = os.environ.get("HTTPS_PROXY"); s3 = fs.S3FileSystem(anonymous=True, region="us-west-2", **({"proxy_options": p} if p else {}))
    d = ds.dataset(f"{fetch.B}/release/{fetch.latest()}/theme=divisions/type=division_area", filesystem=s3, format="parquet")
    t = d.to_table(columns=["class", "geometry"], filter=ds.field("subtype").isin(["country", "dependency"]) & (ds.field("country") == code))
    return shapely.union_all([shapely.make_valid(shapely.from_wkb(r["geometry"])) for r in t.to_pylist() if r["class"] == "land"])

def pieces(g):
    x0, y0, x1, y1 = g.bounds; high = .7; cells = []; shapely.prepare(g)
    for j in range(math.floor(y0 / high), math.floor(y1 / high) + 1):
        y = j * high; wide = round(77 / 111.2 / math.cos(math.radians(y + high / 2)), 2)
        for i in range(math.floor(x0 / wide), math.floor(x1 / wide) + 1):
            q = shapely.intersection(g, shapely.box(i * wide, y, (i + 1) * wide, y + high))
            if not q.is_empty and q.area > 0: cells.append(q)
    done = []                           # small ones without a neighbour, such as remote islands
    while cells:                        # the smallest piece goes to the neighbour with the longest common border
        k = min(range(len(cells)), key=lambda n: area(cells[n])); s = cells[k]
        if area(s) >= SMALL: break
        near = [(shapely.length(shapely.intersection(shapely.boundary(s), shapely.boundary(c))) if shapely.intersects(s, c) else 0, -shapely.distance(s, c), n)
                for n, c in enumerate(cells) if n != k and fits(s, c)]
        if near: _, d, n = max(near); cells[n] = shapely.union_all([cells[n], s])
        else: done.append(s)
        del cells[k]
    return cells + done
def fits(a, b):
    x0, y0, x1, y1 = shapely.total_bounds([a, b]); return x1 - x0 <= WIDE and y1 - y0 <= WIDE

def main():
    code, limit, jobs = sys.argv[1], float(sys.argv[2]), int(sys.argv[3]); start = time.time(); out = f"work/whole/{code}"; os.makedirs(out, exist_ok=True)
    plan = out + "/plan.json"
    if not os.path.exists(plan): json.dump([shapely.to_wkb(q, hex=True) for q in pieces(country(code))], open(plan, "w"))
    cells = [shapely.from_wkb(q) for q in json.load(open(plan))]
    print(code, len(cells), "pieces,", round(sum(map(area, cells))), "km2, largest", round(max(map(area, cells))), flush=True)
    if "--plan" in sys.argv: return
    def there(piece): return os.path.exists(f"{out}/{piece}.map") or os.path.exists(f"{out}/{piece}.none")
    def one(n):
        piece = f"{LETTER[code]}{n:02d}"
        if there(piece) or time.time() - start > limit: return
        name = f"{code} {n + 1}"; w = f"work/{name}"; t = time.time(); os.makedirs(w, exist_ok=True); g = cells[n]; c = shapely.point_on_surface(g)
        open(w + ".wkb", "wb").write(shapely.to_wkb(g)); log = open(f"{out}/{piece}.log", "w")
        for step in (["fetch.py", "--name", name, "--boundary", w + ".wkb"], ["pack.py", "--name", name, f"--center={c.y},{c.x}", "--out", f"work/unfinished/{piece}.map"]):
            if subprocess.run([sys.executable, "tools/" + step[0]] + step[1:], stdout=log, stderr=log).returncode: print("FAILED", piece, step[0], flush=True); return
            if step[0] == "fetch.py" and area(g) < SMALL and not pq.read_metadata(w + "/segment.parquet").num_rows:
                open(f"{out}/{piece}.none", "w").close(); shutil.rmtree(w); os.remove(w + ".wkb"); print(piece, "has no paths, left out", flush=True); return
        for e in ("geo", "map"): shutil.move(f"work/unfinished/{piece}.{e}", f"{out}/{piece}.{e}")
        shutil.rmtree(w); os.remove(w + ".wkb"); print(piece, "%d km2, %d s, %.1f MB" % (area(g), time.time() - t, os.path.getsize(f"{out}/{piece}.map") / 1e6), flush=True)
    with ThreadPoolExecutor(jobs) as ex: list(ex.map(one, range(len(cells))))
    print("left", sum(not there(f"{LETTER[code]}{n:02d}") for n in range(len(cells))), "after %d s" % (time.time() - start))
if __name__ == "__main__": main()
