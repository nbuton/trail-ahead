"""Lists the departments for the phone app: python3 tools/map_list.py work/maps phone/app/assets/maps 60

Copies the .map and .geo files of tools/pack.py there and writes list.json beside them.
The last argument is the department that is built into the watch app: the phone needs only its .geo file."""
import glob, json, os, shutil, struct, sys, zlib
src, out, built_in = sys.argv[1:4]
os.makedirs(out, exist_ok=True)
rows = []
for f in sorted(glob.glob(src + "/*.map")):
    code = os.path.splitext(os.path.basename(f))[0]
    b = open(f, "rb").read()
    n = int.from_bytes(b[:4], "big")
    h = json.loads(b[4:4 + n])
    junctions, rows_, columns, x0, y0, dx, dy = struct.unpack(">3i4d", open(f[:-4] + ".geo", "rb").read(44))
    rows.append(dict(builtIn=code == built_in, id=int(code, 36), code=code, name=h["name"], bytes=len(b), version=zlib.crc32(b) & 0xffffff,
                     west=x0, north=y0, east=x0 + dx * columns, south=y0 + dy * rows_))
    for e in ("geo",) if code == built_in else ("map", "geo"):
        shutil.copy(f"{f[:-4]}.{e}", out)
json.dump(rows, open(out + "/list.json", "w"), ensure_ascii=False)
print(len(rows), "departments,", round(sum(r["bytes"] for r in rows if not r["builtIn"]) / 1e6, 1), "MB")
