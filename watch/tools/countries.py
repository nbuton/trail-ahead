"""Prepares the maps of a country for download by the phone app: python3 tools/countries.py out CODE "Name" maps... [--border]

Adds the country to the folder `out`: out/CODE holds its .map files, its .geo files packed as .geo.z, and list.json, and out/countries.json lists every
country with its files, their sizes and checksums, list.json last. France is made from work/maps of tools/france.py. With --border the maps are strips along the French border (tools/borders.py), otherwise tools/whole.py makes them: the phone
leaves a strip out once the whole country is there. GitHub takes files of up to 100 MB. A places.json beside the maps goes along."""
import argparse, json, os, shutil, struct, zlib

def main():
    a = argparse.ArgumentParser(); a.add_argument("out"); a.add_argument("code"); a.add_argument("name"); a.add_argument("maps", nargs="+")
    a.add_argument("--border", action="store_true"); o = a.parse_args()
    d = os.path.join(o.out, o.code); shutil.rmtree(d, ignore_errors=True); os.makedirs(d); rows = []; files = []
    def add(name, b):
        if len(b) > 100e6: raise SystemExit(name + ": too large for GitHub")
        open(os.path.join(d, name), "wb").write(b); files.append([name, len(b), zlib.crc32(b)])
    for f in sorted(o.maps):
        code = os.path.splitext(os.path.basename(f))[0]; b = open(f, "rb").read(); h = json.loads(b[4:4 + int.from_bytes(b[:4], "big")])
        _, n, m, x0, y0, dx, dy = struct.unpack(">3i4d", open(f[:-4] + ".geo", "rb").read(44))
        r = dict(id=int(code, 36), code=code, name=h["name"], country=o.code, bytes=len(b), version=zlib.crc32(b) & 0xffffff,
                 west=x0, north=y0, east=x0 + dx * m, south=y0 + dy * n)
        if r["id"] >= 100000: raise SystemExit(code + ": at most three characters")
        if o.border: r["border"] = code[:2]
        rows.append(r)
        add(code + ".map", b); p = zlib.compressobj(9, wbits=-15); add(code + ".geo.z", p.compress(open(f[:-4] + ".geo", "rb").read()) + p.flush())
    towns = os.path.join(os.path.dirname(o.maps[0]), "places.json")           # tools/places.py, for the search in the phone app
    if os.path.exists(towns) and not o.border: add("places.json", open(towns, "rb").read())
    add("list.json", json.dumps(rows, ensure_ascii=False).encode())
    p = o.out + "/countries.json"; all_ = [c for c in (json.load(open(p)) if os.path.exists(p) else []) if c["code"] != o.code]
    all_ = sorted(all_ + [dict(code=o.code, name=o.name, files=files)], key=lambda c: (c["code"] != "FR", c["code"] != "XB", c["name"]))
    json.dump(all_, open(p, "w"), ensure_ascii=False, indent=1); print(o.name, len(rows), "maps,", round(sum(q[1] for q in files) / 1e6), "MB")
if __name__ == "__main__": main()
