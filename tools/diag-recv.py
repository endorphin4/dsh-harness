#!/usr/bin/env python3
"""最小 8099 接收端：只收 App 自报（/upload?name=xxx）和镜像 PUT（/put?name=xxx）。

App 的 Diag.uploadBytes 是 POST /upload?name=<名字>，body 就是截图 PNG 或 DOM 文本。
落到 _diag/ 目录，我这边直接读文件。
"""
import os
import re
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "_diag")
os.makedirs(OUT, exist_ok=True)


class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def _save(self, path_hint):
        q = parse_qs(urlparse(self.path).query)
        name = (q.get("name") or [path_hint or "unnamed"])[0]
        name = re.sub(r"[^A-Za-z0-9._-]", "_", name)[:120]
        n = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(n) if n else b""
        dst = os.path.join(OUT, name)
        with open(dst, "wb") as f:
            f.write(body)
        print("收到 %s %d B" % (name, len(body)), flush=True)
        self.send_response(200)
        self.send_header("Content-Length", "2")
        self.end_headers()
        self.wfile.write(b"ok")

    def do_POST(self):
        self._save("upload")

    def do_PUT(self):
        self._save("put")

    def do_GET(self):
        # 清单之类：没有就 404，别打扰
        self.send_response(404)
        self.send_header("Content-Length", "0")
        self.end_headers()

    def log_message(self, *a):
        pass


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8099
    ThreadingHTTPServer(("127.0.0.1", port), H).serve_forever()
