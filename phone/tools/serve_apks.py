"""Offers files to a phone on the same Wi-Fi: python3 serve_apks.py <this computer's address> file.apk ... Ends by itself after two hours.
The address of the page has a random part, so that others on the network can't guess it. Broken downloads can go on where they stopped."""
import html, http.server, os, re, secrets, sys, threading
host, files = sys.argv[1], {os.path.basename(f): f for f in sys.argv[2:]}
key = secrets.token_hex(3)

class Handler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def do_HEAD(self): self.do_GET()
    def do_GET(self):
        parts = self.path.strip("/").split("/")
        if parts[0] != key or len(parts) > 2 or len(parts) == 2 and parts[1] not in files: return self.send_error(404)
        if len(parts) == 1:
            rows = "".join(f'<p><a href="/{key}/{html.escape(n)}">{i}. {html.escape(n)}</a><br>{os.path.getsize(f) / 1e6:.1f} Mo</p>' for i, (n, f) in enumerate(files.items(), 1))
            b = f'<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Montre</title><body style="font:20px sans-serif;margin:24px;line-height:1.5">{rows}'.encode()
            self.send_response(200); self.send_header("Content-Type", "text/html; charset=utf-8"); self.send_header("Content-Length", str(len(b))); self.end_headers()
            if self.command == "GET": self.wfile.write(b)
            return
        path = files[parts[1]]; size = os.path.getsize(path); a, b = 0, size - 1
        m = re.fullmatch(r"bytes=(\d+)-(\d*)", self.headers.get("Range", ""))
        if m:
            a = int(m[1]); b = min(b, int(m[2])) if m[2] else b
            if a > b:
                self.send_response(416); self.send_header("Content-Range", f"bytes */{size}"); self.send_header("Content-Length", "0"); return self.end_headers()
        self.send_response(206 if m else 200)
        if m: self.send_header("Content-Range", f"bytes {a}-{b}/{size}")
        for k, v in (("Content-Type", "application/vnd.android.package-archive"), ("Content-Length", str(b - a + 1)), ("Accept-Ranges", "bytes"), ("ETag", f'"{size}-{int(os.path.getmtime(path))}"'), ("Content-Disposition", f'attachment; filename="{parts[1]}"')): self.send_header(k, v)
        self.end_headers()
        if self.command == "HEAD": return
        left = b - a + 1
        with open(path, "rb") as f:
            f.seek(a)
            while left:
                d = f.read(min(left, 1 << 18))
                if not d: return
                self.wfile.write(d); left -= len(d)
        print("sent", parts[1], "from", a, "to", b, flush=True)

s = http.server.ThreadingHTTPServer((host, 8765), Handler); s.daemon_threads = True
print(f"http://{host}:8765/{key}", flush=True)
threading.Timer(7200, s.shutdown).start(); s.serve_forever(); os._exit(0)
