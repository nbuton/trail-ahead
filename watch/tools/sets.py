"""Makes the map apps for the watch, each with its own departments: python3 tools/sets.py sets.json maps out

sets.json lists them: [{"folder": "plaine", "id": "<32 hex digits>", "name": "Map of the plain", "maps": ["75", "77"]}, ...]. The id
tells the watch that they are different apps; it must stay the same for updates. An entry with "app" is another app without maps,
such as the slope field, from that folder. "nameFrench" is the name on a watch set to French. Each folder in `out` can be compiled."""
import json, os, re, shutil, subprocess, sys
HERE = os.path.dirname(os.path.abspath(__file__)); APP = os.path.join(HERE, "..", "app")

def main(sets, maps, out, only=None):
    for s in json.load(open(sets)):
        if only and s["folder"] != only: continue
        d = os.path.join(out, s["folder"])
        if os.path.exists(d): shutil.rmtree(d)
        if "app" in s:
            shutil.copytree(os.path.join(HERE, "..", s["app"]), d); shutil.copytree(APP + "/shared", d + "/shared")
            t = open(d + "/monkey.jungle").read(); open(d + "/monkey.jungle", "w").write(t.replace("../app/shared", "shared"))
        else: shutil.copytree(APP, d, ignore=shutil.ignore_patterns("resources-map"))
        def sub(f, a, b):
            t = open(f"{d}/{f}", encoding="utf-8").read(); t, n = re.subn(a, lambda m: m[1] + b + m[2], t, count=1)
            if n != 1: raise SystemExit(f"{f}: {a} not found")
            open(f"{d}/{f}", "w", encoding="utf-8").write(t)
        sub("manifest.xml", r'(<iq:application [^>]*?id=")[^"]*(")', s["id"])
        for f, name in (("resources/resources.xml", s["name"]), ("resources-fre/strings.xml", s.get("nameFrench", s["name"]))): sub(f, r'(<string id="AppName">)[^<]*(<)', name)
        sub("resources/resources.xml", r'(<string id="AppKey">)[^<]*(<)', s["folder"])
        if "maps" in s: subprocess.run([sys.executable, os.path.join(HERE, "embed.py"), "--app", d] + [f"{maps}/{c}.map" for c in s["maps"]], check=True)
if __name__ == "__main__": main(*sys.argv[1:])
