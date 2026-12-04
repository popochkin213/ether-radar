#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Локальная раздача EtherRadar APK + QR. Только этот файл, без листинга."""

import hashlib
import io
import os
import socket
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

ROOT = os.path.dirname(os.path.abspath(__file__))
APK = os.path.join(ROOT, "EtherRadar-v1.0.apk")
PORT = 8000

try:
    import qrcode
except Exception:
    qrcode = None


def lan_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("8.8.8.8", 80))
        return s.getsockname()[0]
    except OSError:
        return "127.0.0.1"
    finally:
        s.close()


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def qr_png(data):
    if qrcode is None:
        return None
    img = qrcode.make(data, box_size=14, border=4)
    buf = io.BytesIO()
    img.save(buf, format="PNG")
    return buf.getvalue()


PAGE = """<!doctype html>
<html lang="ru"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Скачать ЭФИР</title>
<style>
:root{--bg:#03070b;--s:#081017;--n:#3bff9e;--c:#54d9ff;--t:#ddfbef;--d:#6f8f93}
*{box-sizing:border-box}body{margin:0;min-height:100vh;padding:28px 18px 42px;
background:radial-gradient(circle at 50% -10%,#0a1f18,var(--bg) 60%);color:var(--t);
font:15px/1.55 system-ui,-apple-system,"Segoe UI",sans-serif;display:flex;justify-content:center}
.w{width:100%;max-width:520px}.tag{color:var(--d);font:11px/1.4 monospace;letter-spacing:.14em}
h1{margin:6px 0 2px;color:var(--n);font:700 32px/1.1 monospace;letter-spacing:.12em}
.sub{margin:0 0 20px;color:var(--d);font-size:13px}
.btn{display:block;width:100%;padding:17px 20px;border-radius:14px;background:var(--n);
color:#031006;text-decoration:none;font:700 16px/1 monospace;letter-spacing:.06em;
text-align:center;box-shadow:0 10px 30px rgba(59,255,158,.18)}
.qr{margin:18px auto 0;width:210px;padding:12px;background:#fff;border-radius:12px}
.qr img{display:block;width:100%;height:auto}
.cap{text-align:center;color:var(--d);font:11px/1.5 monospace;margin-top:8px}
.card{margin-top:18px;padding:16px;border:1px solid #16323a;background:var(--s);
border-radius:14px;font-size:13px}.card b{color:var(--n)}
.meta{margin-top:14px;padding:12px;border:1px dashed #16323a;border-radius:10px;
color:var(--d);font:11px/1.6 monospace;word-break:break-all}
code{color:var(--c);font-family:monospace}
</style></head><body><div class="w">
<div class="tag">ЛОКАЛЬНАЯ СЕТЬ · ТОЛЬКО APK</div>
<h1>ЭФИР</h1>
<p class="sub">Android 8+ · $size · радар невидимого мира</p>
<a class="btn" href="/$name" download>СКАЧАТЬ APK</a>
<div class="qr"><img src="/qr.png" alt="QR"></div>
<div class="cap">наведи камеру телефона</div>
<div class="card"><b>Что внутри:</b> живой Wi-Fi/BLE-радар, «кто рядом», охота за
сигналом, детектор хвостов, BLE-маяк, аудит своей сети, WiGLE/GPX.</div>
<div class="meta">файл: $name<br>размер: $size<br>sha256: $sha</div>
<p class="cap">Сервер работает только пока открыт Python на компьютере.<br>
Телефон должен быть в той же Wi-Fi-сети.</p>
</div></body></html>"""


class Handler(BaseHTTPRequestHandler):
    server_version = "EtherShare/1.0"
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        sys.stdout.write("[http] " + (fmt % args) + "\n")
        sys.stdout.flush()

    def send_bytes(self, code, ctype, data, head=False):
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        if not head:
            self.wfile.write(data)

    def do_GET(self):
        path = self.path.split("?", 1)[0]
        if path in ("/", "/index.html"):
            url = "http://%s:%d/" % (lan_ip(), PORT)
            page = (PAGE.replace("$name", os.path.basename(APK))
                    .replace("$size", "%.1f МБ" % (os.path.getsize(APK) / (1024 * 1024)))
                    .replace("$sha", sha256(APK)))
            self.send_bytes(200, "text/html; charset=utf-8", page.encode("utf-8"))
        elif path == "/qr.png":
            qr = qr_png("http://%s:%d/%s" % (lan_ip(), PORT, os.path.basename(APK)))
            self.send_bytes(200, "image/png", qr or b"")
        elif path in ("/" + os.path.basename(APK), "/download"):
            data = open(APK, "rb").read()
            self.send_response(200)
            self.send_header("Content-Type", "application/vnd.android.package-archive")
            self.send_header("Content-Disposition",
                             'attachment; filename="%s"' % os.path.basename(APK))
            self.send_header("Content-Length", str(len(data)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(data)
        else:
            self.send_bytes(404, "text/plain; charset=utf-8", b"not found\n")

    def do_HEAD(self):
        self.do_GET()


def main():
    if not os.path.isfile(APK):
        raise SystemExit("APK не найден: " + APK)
    ip = lan_ip()
    print("=" * 58)
    print("  ЭФИР // APK SHARE")
    print("=" * 58)
    print("  файл:    %s (%.1f МБ)" % (os.path.basename(APK),
                                        os.path.getsize(APK) / (1024 * 1024)))
    print("  страница: http://%s:%d/" % (ip, PORT))
    print("  APK:      http://%s:%d/%s" % (ip, PORT, os.path.basename(APK)))
    print("  QR:       preview/download-qr.png")
    print("  стоп: Ctrl+C")
    httpd = ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    httpd.daemon_threads = True
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        httpd.server_close()


if __name__ == "__main__":
    main()
