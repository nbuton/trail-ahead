"""Makes the unsigned maps app without copying all maps from computer to computer:
python3 tools/maps_apk.py skeleton.apk app_with_maps.apk out.apk [more.map ...]
The skeleton (tools/build_maps.sh with only list.json) gives the manifest; the maps come from an older app and from files."""
import json, os, shutil, sys, zipfile
sk, old, out, more = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4:]
with zipfile.ZipFile(sk) as s, zipfile.ZipFile(old) as o, zipfile.ZipFile(out, "w") as z:
    done = set()
    def put(name, method, source, size):
        i = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0)); i.compress_type = method; i.file_size = size
        at = z.fp.tell() + 30 + len(name.encode())
        if method == zipfile.ZIP_STORED: i.extra = b"\0" * (-at % 4)         # Android reads these in place
        with z.open(i, "w") as f: shutil.copyfileobj(source, f, 1 << 20)
        done.add(name)
    for e in s.infolist():
        with s.open(e) as f: put(e.filename, e.compress_type, f, e.file_size)
    for p in more:
        with open(p, "rb") as f: put("assets/maps/" + os.path.basename(p), zipfile.ZIP_STORED, f, os.path.getsize(p))
    for e in o.infolist():
        if e.filename.startswith("assets/maps/") and e.filename not in done:
            with o.open(e) as f: put(e.filename, e.compress_type, f, e.file_size)
    for a in json.loads(s.read("assets/maps/list.json")):
        for end in ("map", "geo"):
            n = f"assets/maps/{a['code']}.{end}"
            if n not in done: raise SystemExit("missing: " + n)
        if z.getinfo(f"assets/maps/{a['code']}.map").file_size != a["bytes"]: raise SystemExit("wrong size: " + a["code"])
print(len(done), "files,", os.path.getsize(out), "bytes")
