"""Makes the maps of the strips abroad along the French border: python3 tools/borders.py [km] [code,...]

Each strip becomes work/borders/<code>.map and .geo, for the phone app only. A strip reaches `km` (25) beyond the border."""
import math, os, shutil, subprocess, sys, types
import shapely, pyarrow.dataset as ds, pyarrow.fs as fs
from shapely.ops import transform
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import fetch
STRIPS = {"ITF": ("IT", "Italie, frontière", 45.79, 6.97), "CHF": ("CH", "Suisse, frontière", 46.03, 7.11), "ESF": ("ES", "Espagne, frontière", 42.63, .52),
          "ADF": ("AD", "Andorre", 42.51, 1.52), "DEF": ("DE", "Allemagne, frontière", 48.0, 7.8), "LUF": ("LU", "Luxembourg, frontière", 49.5, 6.0),
          "BEF": ("BE", "Belgique, frontière", 50.0, 4.6), "MCF": ("MC", "Monaco", 43.735, 7.42)}
KM = float(sys.argv[1]) if len(sys.argv) > 1 else 25; ONLY = sys.argv[2].split(",") if len(sys.argv) > 2 else list(STRIPS)
METRO = shapely.box(-5.5, 41, 10, 51.5); OUT = "work/borders"

def countries():
    p = os.environ.get("HTTPS_PROXY"); s3 = fs.S3FileSystem(anonymous=True, region="us-west-2", **({"proxy_options": p} if p else {}))
    d = ds.dataset(f"{fetch.B}/release/{fetch.latest()}/theme=divisions/type=division_area", filesystem=s3, format="parquet")
    t = d.to_table(columns=["country", "class", "geometry"], filter=(ds.field("subtype") == "country") & ds.field("country").isin(["FR"] + [s[0] for s in STRIPS.values()]))
    out = {}
    for r in t.to_pylist():
        if r["class"] == "land": out.setdefault(r["country"], []).append(shapely.intersection(shapely.make_valid(shapely.from_wkb(r["geometry"])), METRO))
    return {c: shapely.union_all(g) for c, g in out.items()}

def main():
    os.makedirs(OUT, exist_ok=True); c = countries(); france = c["FR"]; print({k: round(g.area, 3) for k, g in c.items()}, flush=True)
    for code in ONLY:
        country, name, la, lo = STRIPS[code]
        if os.path.exists(f"{OUT}/{code}.map"): continue
        q = math.cos(math.radians(la)); f = transform(lambda x, y: (x * q, y), shapely.intersection(france, shapely.box(-2.5, 42, 8.4, 51.2)))
        near = transform(lambda x, y: (x / q, y), shapely.buffer(shapely.simplify(f, .002), KM / 111.2))
        g = shapely.intersection(c[country], near); w = f"work/{name}"; os.makedirs(w, exist_ok=True)
        open(f"{w}/boundary.wkb", "wb").write(shapely.to_wkb(g)); print(code, name, "%.0f km2" % (g.area * q * 111.2 ** 2), flush=True)
        subprocess.run([sys.executable, "tools/fetch.py", "--name", name, "--boundary", f"{w}/boundary.wkb"], check=True, stdout=subprocess.DEVNULL)
        subprocess.run([sys.executable, "tools/pack.py", "--name", name, "--center", f"{la},{lo}", "--out", f"work/unfinished/{code}.map"], check=True, stdout=subprocess.DEVNULL)
        for e in ("geo", "map"): shutil.move(f"work/unfinished/{code}.{e}", f"{OUT}/{code}.{e}")
        shutil.rmtree(w); print("  %.1f MB" % (os.path.getsize(f"{OUT}/{code}.map") / 1e6), flush=True)
if __name__ == "__main__": main()
