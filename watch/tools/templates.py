"""Builds the empty map apps for the page web/, which puts maps into them: python3 tools/templates.py monkeybrains.jar key.der out [seconds] [watch ...]

`out` gets <watch>-<places>.prg.gz for each watch and number of places, and watches.json with the largest file that the page may make. Every place takes about
18 bytes of the watch's memory all the time, even an empty one, so there are several sizes. The page signs the finished file with the user's own key,
so any key will do here: use a throwaway one. A file that is done is left out the next time, so it can stop after some seconds and go on later;
use an empty folder for a new version of the watch app. JAVA is the java to use, JOBS how many run at once (up to 3 GB of memory each)."""
import gzip, json, os, re, shutil, subprocess, sys, tempfile, time
from concurrent.futures import ThreadPoolExecutor
HERE = os.path.dirname(os.path.abspath(__file__)); WATCH = os.path.join(HERE, "..")
SIZES = [400, 1000, 1800, 2800]
LIMIT = 65_000_000                      # Garmin's limit is 67108864 bytes
# These watches keep the list of places in the app's memory: with 2800 the field stops (simulator).
SMALL = {"venu2", "venu2plus", "venu2s", "venusq2", "venusq2m"}; SMALL_SIZES = [400, 1000, 1400]; SMALL_LIMIT = 31_000_000

def pages(n): return n // 32 + 80       # 64 blocks per page, 2 blocks per place, and up to 3 pages that are not full for each map

def main(jar, key, out, seconds=1e9, *only):
    end = time.time() + float(seconds); os.makedirs(out, exist_ok=True); work = tempfile.mkdtemp()
    names = json.load(open(os.path.join(WATCH, "watches.json"))); app = json.load(open(os.path.join(WATCH, "sets.json")))[0]
    devices = re.findall(r'<iq:product id="(\w+)"', open(os.path.join(WATCH, "app", "manifest.xml")).read())
    sizes = {d: SMALL_SIZES if d in SMALL else SIZES for d in devices}
    subprocess.run([sys.executable, os.path.join(HERE, "sets.py"), os.path.join(WATCH, "sets.json"), "maps", work, app["folder"]], check=True)
    for n in sorted({n for s in sizes.values() for n in s}):
        shutil.copytree(os.path.join(work, app["folder"]), f"{work}/{n}")
        subprocess.run([sys.executable, os.path.join(HERE, "embed.py"), "--app", f"{work}/{n}", "--slots", str(n), str(pages(n))], check=True, stdout=subprocess.DEVNULL)
    def build(job):
        d, n = job; z = os.path.join(out, f"{d}-{n}.prg.gz")
        if os.path.exists(z): return True
        if time.time() > end: return False
        own = f"{work}/{d}-{n}"; shutil.copytree(f"{work}/{n}", own); prg = own + "/out/x.prg"; os.mkdir(own + "/out")      # the compiler also writes beside its output: two jobs must not share a folder
        r = subprocess.run([os.environ.get("JAVA", "java"), "-Dfile.encoding=UTF-8", "-Djava.awt.headless=true", "-Xmx3g", "-jar", jar,
            "-f", own + "/monkey.jungle", "-d", d, "-y", key, "-o", prg, "-r"], capture_output=True, text=True)
        if r.returncode or not os.path.exists(prg): print(f"{d} {n} failed\n{(r.stdout + r.stderr)[-600:]}", flush=True); return False
        with open(z + ".part", "wb") as f: f.write(gzip.compress(open(prg, "rb").read(), 9, mtime=0))
        os.replace(z + ".part", z); shutil.rmtree(own); print(d, n, flush=True); return True
    with ThreadPoolExecutor(int(os.environ.get("JOBS", 1))) as pool: done = list(pool.map(build, [(d, n) for d in only or devices for n in sizes[d]]))
    table = dict((z, n) for n, z in re.findall(r"^\| ([^|]+) \| \[trail-ahead-([^]]*)\.zip\]", open(os.path.join(WATCH, "..", "docs", "watches.md"), encoding="utf-8").read(), re.M))
    json.dump([dict(id=d, name=table[names[d]], limit=SMALL_LIMIT if d in SMALL else LIMIT, sizes=sizes[d]) for d in devices], open(os.path.join(out, "watches.json"), "w"), indent=1)      # last: names as in docs/watches.md
    shutil.rmtree(work); print("done" if all(done) else f"{done.count(False)} left, run it again")
if __name__ == "__main__": main(*sys.argv[1:])
