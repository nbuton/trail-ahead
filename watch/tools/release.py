"""Builds the files of a release for every watch: python3 tools/release.py monkeybrains.jar developer_key.der out [seconds] [watch ...]

`out` gets a zip for each watch, named as in watches.json, with OFFLINEMAP.PRG and PENTE.PRG in it. Watches with too little memory for the map get
only PENTE.PRG. The two files for the Forerunner 165 are also there by themselves, for older links, and SHA256SUMS.txt lists everything once
all watches are done. Nothing has departments built in (sets.json). A watch that is done is left out the next time, so it can stop after some seconds and go on later; use an empty folder for a new version.
Every watch needs its device files from Garmin's SDK Manager. JAVA is the java to use."""
import hashlib, json, os, re, shutil, subprocess, sys, tempfile, time, zipfile
HERE = os.path.dirname(os.path.abspath(__file__)); WATCH = os.path.join(HERE, "..")

def products(app):
    return re.findall(r'<iq:product id="(\w+)"', open(os.path.join(WATCH, app, "manifest.xml")).read())

def main(jar, key, out, seconds=1e9, *only):
    end = time.time() + float(seconds); os.makedirs(out, exist_ok=True); work = tempfile.mkdtemp()
    sets = json.load(open(os.path.join(WATCH, "sets.json")))
    subprocess.run([sys.executable, os.path.join(HERE, "sets.py"), os.path.join(WATCH, "sets.json"), "maps", work], check=True)
    names = json.load(open(os.path.join(WATCH, "watches.json"))); devices = products("slope")
    if set(names) != set(devices) or not set(products("app")) <= set(devices): raise SystemExit("watches.json and the manifests differ")
    zips = {f"trail-ahead-{n}.zip" for n in names.values()}
    for doc in ("watches.md", "watches.fr.md"):     # the docs must link to exactly these files
        if set(re.findall(r"download/(trail-ahead-[^)]*)", open(os.path.join(WATCH, "..", "docs", doc), encoding="utf-8").read())) != zips: raise SystemExit(f"{doc} links to other files")
    if any(not re.fullmatch(r"[a-z0-9.-]+", z) for z in zips): raise SystemExit("GitHub would change a file name")
    has = {s["folder"]: products(s.get("app", "app")) for s in sets}; left = 0
    for d in only or devices:
        z = os.path.join(out, f"trail-ahead-{names[d]}.zip")
        if os.path.exists(z): continue
        if time.time() > end: left += 1; continue
        files = []
        for s in sets:
            if d not in has[s["folder"]]: continue
            prg = os.path.join(work, d, s["file"]); os.makedirs(os.path.dirname(prg), exist_ok=True)
            r = subprocess.run([os.environ.get("JAVA", "java"), "-Dfile.encoding=UTF-8", "-Djava.awt.headless=true", "-Xmx2g", "-jar", jar,
                "-f", os.path.join(work, s["folder"], "monkey.jungle"), "-d", d, "-y", key, "-o", prg, "-r"], capture_output=True, text=True)
            if r.returncode or not os.path.exists(prg): raise SystemExit(f"{d} {s['folder']} failed\n{r.stdout}{r.stderr}")
            files.append((prg, s["file"]))
        if d == "fr165":
            for prg, name in files: shutil.copy(prg, os.path.join(out, name))
        with zipfile.ZipFile(z + ".part", "w", zipfile.ZIP_DEFLATED) as f:
            for prg, name in files: f.write(prg, name)
        os.replace(z + ".part", z)
        print(d, " ".join(name for _, name in files), flush=True)
    shutil.rmtree(work)
    if not left and not only:
        done = sorted(zips | {s["file"] for s in sets})
        with open(os.path.join(out, "SHA256SUMS.txt"), "w") as f:
            for n in done: f.write(hashlib.sha256(open(os.path.join(out, n), "rb").read()).hexdigest() + "  " + n + "\n")
    print("done" if not left else f"{left} watches left, run it again")
if __name__ == "__main__": main(*sys.argv[1:])
