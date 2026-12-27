"""Writes app/assets/france.json: python3 tools/archive.py MapsOfFrance.apk address app/assets/france.json

The app downloads the maps of France straight out of the file at the address, which must never change: a zip with the maps in assets/maps
(made by tools/build_maps.sh). For each map this notes where its bytes lie there, how many, and their checksum. A .geo.z file is packed as in the zip."""
import json, os, struct, sys, zipfile, zlib
apk, url, out = sys.argv[1:4]; files = []
with zipfile.ZipFile(apk) as z, open(apk, "rb") as f:
    maps = json.loads(z.read("assets/maps/list.json"))
    want = {f"assets/maps/{a['code']}.{e}": f"{a['code']}.{e}" for a in maps for e in ("map", "geo")}
    for i in sorted((i for i in z.infolist() if i.filename in want), key=lambda i: i.header_offset):
        name = want.pop(i.filename); packed = i.compress_type == zipfile.ZIP_DEFLATED
        if packed == name.endswith(".map"): raise SystemExit(name + ": maps must be stored, .geo files deflated")
        f.seek(i.header_offset); h = f.read(30); at = i.header_offset + 30 + sum(struct.unpack("<HH", h[26:30])); f.seek(at)
        files.append([name + (".z" if packed else ""), i.compress_size, at, zlib.crc32(f.read(i.compress_size))])
if want: raise SystemExit("missing: " + ", ".join(want))
json.dump(dict(archive=url, code="FR", name="France", files=files, list=maps), open(out, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print(len(files), "files,", sum(q[1] for q in files), "bytes")
