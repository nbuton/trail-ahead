"""Copy the map app to the watch over USB (MTP), with only the standard library and libusb.

python3 tools/send.py build/OfflineMap.prg OFFLINEMAP.PRG   replaces the app and checks the copy
python3 tools/send.py --remove CARTEALN.PRG                 deletes one of the map apps that are no longer made
python3 tools/send.py --check                               only lists GARMIN/Apps and the free space

The file that was on the watch is first saved as build/previous.prg. If the copy fails, it is put back."""
import argparse, ctypes as C, hashlib, os, signal, struct, subprocess, sys, time

NAMES = ("OFFLINEMAP.PRG", "PENTE.PRG")   # the only files this script ever writes or replaces
RETIRED = ("CARTEALN.PRG", "CARTEALS.PRG")   # and the only others that it deletes, with --remove
NAME = NAMES[0]                              # the one of this run
GARMIN = 0x091E
MARGIN = 1_000_000                           # bytes to leave free on the watch
BUILD = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "build")
PREVIOUS = os.path.join(BUILD, "previous.prg")
KEEP = PREVIOUS + ".keep"                    # exists while the watch may lack a good file: previous.prg must not be overwritten
OK, SESSION_OPEN, FOLDER = 0x2001, 0x201E, 0x3001
ERRORS = {0x2005: "operation not supported", 0x200C: "the watch is full", 0x200D: "the file is write-protected",
          0x200E: "the storage is read-only", 0x200F: "access denied", 0x2013: "the storage is not available", 0x2019: "the watch is busy"}

class Fail(Exception): "An error to show as one line."
class UsbError(Fail): "The USB link itself failed: reconnect before going on."
class Stopped(Fail): "Ctrl-C, or the Terminal window was closed."

def say(s):
    """Print, but carry on when the Terminal window is gone: putting the file back matters more."""
    try: print(s, flush=True)
    except OSError: sys.stdout = open(os.devnull, "w")

# ---------------------------------------------------------------- USB
P = C.c_void_p
class Endpoint(C.Structure):
    _fields_ = [("l", C.c_uint8), ("t", C.c_uint8), ("addr", C.c_uint8), ("attr", C.c_uint8), ("mps", C.c_uint16), ("i", C.c_uint8), ("r", C.c_uint8), ("s", C.c_uint8), ("ex", P), ("exl", C.c_int)]
class Alt(C.Structure):
    _fields_ = [("l", C.c_uint8), ("t", C.c_uint8), ("num", C.c_uint8), ("alt", C.c_uint8), ("nep", C.c_uint8), ("cls", C.c_uint8), ("sub", C.c_uint8), ("proto", C.c_uint8), ("istr", C.c_uint8), ("ep", C.POINTER(Endpoint)), ("ex", P), ("exl", C.c_int)]
class Interface(C.Structure):
    _fields_ = [("alt", C.POINTER(Alt)), ("n", C.c_int)]
class Config(C.Structure):
    _fields_ = [("l", C.c_uint8), ("t", C.c_uint8), ("tot", C.c_uint16), ("nif", C.c_uint8), ("val", C.c_uint8), ("istr", C.c_uint8), ("attr", C.c_uint8), ("mp", C.c_uint8), ("ifs", C.POINTER(Interface)), ("ex", P), ("exl", C.c_int)]

def load():
    for f in ("/opt/homebrew/lib/libusb-1.0.dylib", "/usr/local/lib/libusb-1.0.dylib"):
        if os.path.exists(f): break
    else: raise Fail("libusb was not found. Install it with: brew install libusb")
    L = C.CDLL(f); I, U8, U16 = C.c_int, C.c_uint8, C.c_uint16
    for name, res, args in (
            ("init", I, [C.POINTER(P)]), ("exit", None, [P]), ("error_name", C.c_char_p, [I]),
            ("get_device_list", C.c_ssize_t, [P, C.POINTER(C.POINTER(P))]), ("free_device_list", None, [C.POINTER(P), I]),
            ("get_device_descriptor", I, [P, P]), ("open", I, [P, C.POINTER(P)]), ("close", None, [P]),
            ("get_active_config_descriptor", I, [P, C.POINTER(C.POINTER(Config))]), ("free_config_descriptor", None, [C.POINTER(Config)]),
            ("claim_interface", I, [P, I]), ("release_interface", I, [P, I]), ("reset_device", I, [P]),
            ("bulk_transfer", I, [P, U8, P, I, C.POINTER(I), C.c_uint])):
        fn = getattr(L, "libusb_" + name); fn.restype = res; fn.argtypes = args
    return L

def holders():
    """Running programs that are known to take the watch."""
    try: out = subprocess.run(["ps", "-axo", "comm="], capture_output=True, text=True, timeout=5).stdout
    except Exception: return ""
    known = ("Garmin Express", "Android File Transfer", "MacDroid", "OpenMTP", "Image Capture", "ptpcamerad")
    return ", ".join(k for k in known if any(k in os.path.basename(l) or f"/{k}.app/Contents/MacOS/" in l for l in out.splitlines()))

class Usb:
    """The watch's bulk endpoints. Every transfer has a timeout."""
    def __init__(self):
        self.L = load(); self.ctx = P(); self.h = None; self.claimed = None
        self.check(self.L.libusb_init(C.byref(self.ctx)), "starting libusb")
        try: self.connect()
        except BaseException: self.close(); raise
    def check(self, r, what):
        if r < 0: raise UsbError(f"USB error while {what}: {self.L.libusb_error_name(r).decode()}")
    def busy(self):
        who = holders()
        return Fail("Another program is holding the watch" + (f" (running: {who})" if who else "") + ". Quit it, unplug the watch, plug it in again and retry.")
    def connect(self):
        L = self.L; devs = C.POINTER(P)(); n = L.libusb_get_device_list(self.ctx, C.byref(devs)); self.check(n, "listing devices")
        seen = False
        try:
            for i in range(n):
                d = C.create_string_buffer(18)
                if L.libusb_get_device_descriptor(devs[i], d) < 0 or struct.unpack_from("<H", d, 8)[0] != GARMIN: continue
                seen = True; c = C.POINTER(Config)()
                if L.libusb_get_active_config_descriptor(devs[i], C.byref(c)) < 0: continue
                pick = None
                for k in range(c[0].nif):
                    a = c[0].ifs[k].alt[0]; bulk = [(e.addr, e.mps) for e in (a.ep[j] for j in range(a.nep)) if e.attr & 3 == 2]
                    ins = [e for e in bulk if e[0] & 128]; outs = [e for e in bulk if not e[0] & 128]
                    if ins and outs: pick = (a.num, ins[0][0], outs[0][0], outs[0][1]); break
                L.libusb_free_config_descriptor(c)
                if not pick: continue
                h = P(); r = L.libusb_open(devs[i], C.byref(h))
                if r == -4: continue                       # unplugged meanwhile
                if r in (-3, -6): raise self.busy()
                self.check(r, "opening the watch"); self.h = h
                r = L.libusb_claim_interface(h, pick[0])
                if r in (-3, -6): raise self.busy()
                self.check(r, "claiming the watch"); self.claimed, self.I, self.O, self.mps = pick
                return
        finally: L.libusb_free_device_list(devs, 1)
        raise Fail("The watch is plugged in but not in file transfer (MTP) mode. Unlock it, unplug it and plug it in again." if seen
                   else "The watch was not found. Plug it in with its USB cable, wait a few seconds and retry.")
    def read(self, timeout):
        """Next bytes from the watch, or None when nothing came in time."""
        b = C.create_string_buffer(65536); g = C.c_int()
        r = self.L.libusb_bulk_transfer(self.h, self.I, b, 65536, C.byref(g), int(timeout * 1000))
        if r == -7 and not g.value: return None
        if r != -7: self.check(r, "reading from the watch")
        return b.raw[:g.value]
    def write(self, data, timeout):
        """One USB transfer sequence, closed by an empty packet where the protocol needs it."""
        g = C.c_int(); p = 0
        while p < len(data):
            k = data[p:p + 65536]; self.check(self.L.libusb_bulk_transfer(self.h, self.O, C.create_string_buffer(k, len(k)), len(k), C.byref(g), int(timeout * 1000)), "writing to the watch")
            if not g.value: raise UsbError("USB error while writing to the watch: no progress")
            p += g.value
        if len(data) % self.mps == 0: self.check(self.L.libusb_bulk_transfer(self.h, self.O, C.create_string_buffer(1), 0, C.byref(g), int(timeout * 1000)), "writing to the watch")
    def drop(self):
        if self.h:
            if self.claimed is not None: self.L.libusb_release_interface(self.h, self.claimed)
            self.L.libusb_close(self.h)
        self.h = self.claimed = None
    def reconnect(self, wait=20):
        """Reset the link after a broken transfer and open the watch again."""
        if self.h: self.L.libusb_reset_device(self.h)
        self.drop(); end = time.monotonic() + wait
        while True:
            time.sleep(1)
            try: return self.connect()
            except Fail:
                self.drop()
                if time.monotonic() > end: raise
    def close(self):
        self.drop()
        if self.ctx: self.L.libusb_exit(self.ctx); self.ctx = P()

# ---------------------------------------------------------------- MTP
def text(b, o):
    n = b[o]; return b[o + 1:o + 1 + 2 * n].decode("utf-16le", "replace").rstrip("\0"), o + 1 + 2 * n
def pack_text(s): return struct.pack("B", len(s) + 1) + (s + "\0").encode("utf-16le")

class Watch:
    def __init__(self, usb):
        self.usb = usb; self.opened = False
        try: self.start()
        except BaseException: self.close(); raise
    def start(self):
        self.tid = 0; self.buf = b""; end = time.monotonic() + 5
        while self.usb.read(.4) is not None and time.monotonic() < end: pass     # leftovers of an interrupted run
        r = self.call(0x1002, 1)[0]
        if r == SESSION_OPEN:                                                    # an interrupted run left its session open
            self.tid = 9000; self.call(0x1003); self.tid = 0; r = self.call(0x1002, 1)[0]
        self.ok(r, "opening the session"); self.opened = True
        d = self.get("reading the watch's name", 0x1001); _, o = text(d, 8); o += 2
        for _ in range(5): o += 4 + 2 * struct.unpack_from("<I", d, o)[0]
        _, o = text(d, o); self.model = text(d, o)[0]
        if "165" not in self.model: raise Fail(f"This is a {self.model}, not a Forerunner 165. Nothing was changed.")
        d = self.get("listing the storage", 0x1004); ids = struct.unpack_from("<%dI" % struct.unpack_from("<I", d)[0], d, 4)
        if len(ids) != 1: raise Fail("The watch shows no storage yet. Unlock it and retry." if not ids else f"The watch shows {len(ids)} storages, expected 1.")
        self.storage = ids[0]; self.apps = self.folder(self.folder(0xFFFFFFFF, "garmin"), "apps")
    def ok(self, r, what):
        if r != OK: raise Fail(f"The watch refused {what}: {ERRORS.get(r, 'MTP error')} ({r:#06x})")
    def fill(self, n, end):
        parts = [self.buf]; have = len(self.buf)
        while have < n:
            left = end - time.monotonic(); b = self.usb.read(min(left, 10)) if left > 0 else None
            if b is None and left <= 10: raise UsbError("The watch stopped answering")
            if b: parts.append(b); have += len(b)
        self.buf = b"".join(parts)
    def reply(self, tid, wait):
        """Response code, parameters and data. The incoming bytes are read as one stream of blocks that start with their length."""
        end = time.monotonic() + wait; data = b""
        while True:
            self.fill(12, end); n, kind, code, t = struct.unpack_from("<IHHI", self.buf)
            if n < 12 or kind not in (2, 3, 4): raise UsbError("The watch sent something unexpected")
            self.fill(n, end); body, self.buf = self.buf[12:n], self.buf[n:]
            if t != tid: continue                                                # late answer to an earlier command
            if kind == 2: data = body
            elif kind == 3: return code, struct.unpack("<%dI" % (len(body) // 4), body[:len(body) // 4 * 4]), data
    def call(self, op, *args, payload=None, wait=20):
        t = self.tid; self.tid += 1
        self.usb.write(struct.pack("<IHHI", 12 + 4 * len(args), 1, op, t) + struct.pack("<%dI" % len(args), *args), 5)
        if payload is not None:                                                  # this watch wants header and content as separate transfers
            self.usb.write(struct.pack("<IHHI", 12 + len(payload), 2, op, t), 5); self.usb.write(payload, 20)
        return self.reply(t, wait)
    def get(self, what, op, *args, wait=20):
        r, _, d = self.call(op, *args, wait=wait); self.ok(r, what); return d
    def free(self): return struct.unpack_from("<Q", self.get("reading the free space", 0x1005, self.storage), 14)[0]
    def children(self, parent):
        """(handle, is folder, size, name) of everything in a folder."""
        d = self.get("listing a folder", 0x1007, self.storage, 0, parent); out = []
        for x in struct.unpack_from("<%dI" % struct.unpack_from("<I", d)[0], d, 4):
            i = self.get("describing a file", 0x1008, x); out.append((x, struct.unpack_from("<H", i, 4)[0] == FOLDER, struct.unpack_from("<I", i, 8)[0], text(i, 52)[0]))
        return out
    def folder(self, parent, name):
        f = [c[0] for c in self.children(parent) if c[1] and c[3].lower() == name]
        if len(f) != 1: raise Fail(f"Expected one folder named {name} on the watch, found {len(f)}. Nothing was changed.")
        return f[0]
    def find(self):
        """(handle, size) of our file in GARMIN/Apps, or None."""
        f = [c for c in self.children(self.apps) if c[3].upper() == NAME]
        if len(f) > 1 or f and f[0][1]: raise Fail(f"GARMIN/Apps does not hold one plain {NAME}, so it was left alone.")
        return (f[0][0], f[0][2]) if f else None
    def read(self, f):
        d = self.get("reading the file", 0x1009, f[0], wait=300)
        if len(d) != f[1]: raise Fail(f"Only {len(d)} of {f[1]} bytes could be read from the watch")
        return d
    def delete(self, f): self.ok(self.call(0x100B, f[0], wait=60)[0], "deleting the old file")
    def send(self, d):
        now = pack_text(time.strftime("%Y%m%dT%H%M%S"))
        info = struct.pack("<IHHIHIIIIIIIHII", self.storage, 0x3000, 0, len(d), 0, 0, 0, 0, 0, 0, 0, self.apps, 0, 0, 0) + pack_text(NAME) + now + now + b"\0"
        t = self.tid; self.tid += 1                                              # like call(), with parameters and content
        self.usb.write(struct.pack("<IHHIII", 20, 1, 0x100C, t, self.storage, self.apps), 5)
        self.usb.write(struct.pack("<IHHI", 12 + len(info), 2, 0x100C, t), 5); self.usb.write(info, 20)
        r, p, _ = self.reply(t, 30); self.ok(r, "the new file")
        if len(p) > 1 and p[1] != self.apps: raise Fail("The watch chose another folder for the file")
        self.ok(self.call(0x100D, payload=d, wait=180)[0], "the file's content")
    def verify(self, d):
        f = self.find()
        if not f or f[1] != len(d) or sha(self.read(f)) != sha(d): raise Fail("The copy on the watch differs from the file")
    def recover(self):
        self.opened = False; self.usb.reconnect(); self.start()
    def close(self):
        try:
            if self.opened: self.opened = False; self.call(0x1003, wait=5)
        except Fail: pass
        finally: self.usb.close()

# ---------------------------------------------------------------- Copy
def sha(d): return hashlib.sha256(d).hexdigest()
def mb(n): return f"{n / 1e6:.1f} MB"
def stop(*_): raise Stopped("Interrupted")
def signals(action):
    for s in (signal.SIGINT, signal.SIGTERM, signal.SIGHUP): signal.signal(s, action)

def show(w):
    say(f"Connected: {w.model}, {mb(w.free())} free. GARMIN/Apps:")
    for _, folder, size, name in w.children(w.apps): say(f"  {name:<24}{'folder' if folder else f'{size} bytes'}")

def backup(w, old):
    """Save the watch's file to build/previous.prg and return its content."""
    say(f"Saving the current file ({mb(old[1])})..."); d = w.read(old)
    if os.path.exists(KEEP) and os.path.exists(PREVIOUS):
        say("An earlier copy did not finish, so build/previous.prg is kept as it is."); return open(PREVIOUS, "rb").read()
    os.makedirs(BUILD, exist_ok=True)
    with open(PREVIOUS + ".tmp", "wb") as f: f.write(d); f.flush(); os.fsync(f.fileno())
    os.replace(PREVIOUS + ".tmp", PREVIOUS)
    return d

def restore(w, previous, relink):
    """Bring the watch back to the previous file, or to no file if there was none."""
    if relink: w.recover()
    f = w.find()
    if f and previous is not None and f[1] == len(previous) and sha(w.read(f)) == sha(previous): return
    if f: w.delete(f)
    if previous is not None: w.send(previous); w.verify(previous)

def copy(w, d):
    old = w.find(); free = w.free()
    if old and old[1] == len(d) and sha(w.read(old)) == sha(d):
        if os.path.exists(KEEP): os.remove(KEEP)
        say("The watch already has this version."); return
    room = free + (old[1] if old else 0)
    if room < len(d) + MARGIN: raise Fail(f"Not enough space on the watch: {mb(len(d) + MARGIN)} needed, {mb(room)} available. Nothing was changed.")
    if old: previous = backup(w, old)
    elif os.path.exists(KEEP) and os.path.exists(PREVIOUS): previous = open(PREVIOUS, "rb").read()
    else: previous = None
    if previous is not None: open(KEEP, "w").close()
    try:
        if old: w.delete(old)
        say(f"Sending {mb(len(d))}, do not unplug the watch..."); t = time.monotonic(); w.send(d)
        say(f"Sent in {time.monotonic() - t:.0f} s. Checking..."); w.verify(d)
    except Exception as e:
        signals(signal.SIG_IGN); say(f"{e}. Putting the watch back as it was...")
        try: restore(w, previous, not type(e) is Fail)
        except Exception as e2:
            left = "The previous file is safe in build/previous.prg: plug the watch in again and run this again" if previous is not None else "There was no previous file: plug the watch in again and run this again"
            raise Fail(f"The copy failed and the watch could not be put back ({e2}). {left}.")
        if os.path.exists(KEEP): os.remove(KEEP)
        raise Fail("The copy failed. " + ("The previous file is back on the watch and checked." if previous is not None else "No partial file was left on the watch."))
    if os.path.exists(KEEP): os.remove(KEEP)
    say(f"Copied and checked: {NAME}, {len(d)} bytes, SHA-256 {sha(d)}")

def remove(w):
    old = w.find()
    if not old: say(f"{NAME} is not on the watch."); return
    backup(w, old); w.delete(old)
    if w.find(): raise Fail(f"{NAME} is still on the watch.")
    say(f"Deleted: {NAME}. A copy is in {os.path.basename(PREVIOUS)}.")

def main():
    global NAME, PREVIOUS, KEEP
    a = argparse.ArgumentParser(description="Copy the map app to the watch over USB.")
    a.add_argument("file", nargs="?"); a.add_argument("name", nargs="?", default=NAMES[0])
    a.add_argument("--remove", metavar="NAME", help="delete an app that is no longer made")
    a.add_argument("--check", action="store_true", help="only connect and list GARMIN/Apps and the free space"); o = a.parse_args()
    w = None; signals(stop)
    try:
        d = None
        if o.remove:
            if o.remove.upper() not in RETIRED: raise Fail(f"This script only deletes {', '.join(RETIRED)}.")
            NAME = o.remove.upper(); PREVIOUS = os.path.join(BUILD, f"previous-{NAME[:-4].lower()}.prg"); KEEP = PREVIOUS + ".keep"
        elif not o.check:
            if not o.file: a.error("give the .prg file, or --check")
            if o.name.upper() not in NAMES: raise Fail(f"This script only writes {', '.join(NAMES)}.")
            NAME = o.name.upper()
            if NAME != NAMES[0]: PREVIOUS = os.path.join(BUILD, f"previous-{NAME[:-4].lower()}.prg"); KEEP = PREVIOUS + ".keep"
            try: d = open(o.file, "rb").read()
            except OSError as e: raise Fail(f"{o.file} could not be read: {e.strerror}")
            if d[:4] != bytes.fromhex("d000d00d"): raise Fail(f"{o.file} is not a Connect IQ app.")
        w = Watch(Usb())
        remove(w) if o.remove else show(w) if o.check else copy(w, d)
    except Fail as e: say(e); return 1
    except Exception as e: say(f"Unexpected error: {type(e).__name__}: {e}"); return 1
    finally:
        signals(signal.SIG_IGN)
        if w: w.close()
    return 0
if __name__ == "__main__": sys.exit(main())
