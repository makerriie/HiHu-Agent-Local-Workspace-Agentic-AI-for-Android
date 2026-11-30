#!/usr/bin/env python3
"""Jembatan shell mini HiHu Agent (tanpa dependensi tambahan).

Hanya memakai modul standar Python: http.server, subprocess, json, os.

  POST /command   Authorization: Bearer <BRIDGE_KEY>
                  body: {"command": "...", "cwd": "/path/opsional"}
                  balasan: {"exit_code": 0, "stdout": "...", "stderr": "..."}

  GET  /health    cek hidup (juga butuh Bearer)

Token WAJIB diberikan lewat environment BRIDGE_KEY (tidak ada nilai default
yang disimpan di repositori publik).
Server sengaja hanya mendengarkan di 127.0.0.1:8643 supaya tidak bisa
diakses dari jaringan luar perangkat.
"""

import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import subprocess
import sys
import time

HOST = "127.0.0.1"
PORT = 8643
DEFAULT_KEY = ""
TOKEN = os.environ.get("BRIDGE_KEY", DEFAULT_KEY).strip()
if not TOKEN:
    print(
        "BRIDGE_KEY belum diset. Buat token acak lalu ekspor, contoh:\n"
        "  export BRIDGE_KEY=$(python3 -c 'import secrets;print(secrets.token_hex(16))')",
        file=sys.stderr,
    )
    sys.exit(2)

MAX_STDOUT = 8000
MAX_STDERR = 4000
COMMAND_TIMEOUT = 60
MAX_BODY_BYTES = 256 * 1024


def _clip(text, limit):
    """Potong teks ke batas karakter dengan penanda jelas."""
    if text is None:
        return ""
    if len(text) <= limit:
        return text
    dropped = len(text) - limit
    return text[:limit] + "\n...[dipotong {} karakter]".format(dropped)


def _log(message):
    stamp = time.strftime("%Y-%m-%d %H:%M:%S")
    sys.stderr.write("[{}] {}\n".format(stamp, message))
    sys.stderr.flush()


class BridgeHandler(BaseHTTPRequestHandler):
    server_version = "HiHuBridge/1.0"
    protocol_version = "HTTP/1.1"

    # ---------- util ----------

    def _send_json(self, payload, status=200):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        try:
            self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def _authorized(self):
        header = self.headers.get("Authorization", "")
        expected = "Bearer " + TOKEN
        if header.strip() == expected:
            return True
        _log("401 dari {} (header tidak cocok)".format(self.client_address[0]))
        self._send_json({"error": "unauthorized", "message": "Bearer token tidak valid"}, 401)
        return False

    def _read_json_body(self):
        try:
            length = int(self.headers.get("Content-Length") or 0)
        except ValueError:
            length = 0
        if length <= 0:
            return None
        if length > MAX_BODY_BYTES:
            return None
        raw = self.rfile.read(length)
        try:
            return json.loads(raw.decode("utf-8", "replace"))
        except (ValueError, UnicodeDecodeError):
            return None

    # ---------- routing ----------

    def do_GET(self):
        if not self._authorized():
            return
        if self.path.split("?")[0] in ("/health", "/", "/ping"):
            self._send_json({
                "ok": True,
                "service": "hihu-shell-bridge",
                "port": PORT,
                "cwd": os.getcwd(),
                "time": time.strftime("%Y-%m-%d %H:%M:%S"),
            })
            return
        self._send_json({"error": "not_found", "message": "Gunakan POST /command"}, 404)

    def do_POST(self):
        if not self._authorized():
            return
        if self.path.split("?")[0] not in ("/command", "/run", "/"):
            self._send_json({"error": "not_found", "message": "Endpoint tidak dikenal"}, 404)
            return

        payload = self._read_json_body()
        if not isinstance(payload, dict):
            self._send_json(
                {"error": "bad_request", "message": "Body harus JSON {\"command\": \"...\"}"},
                400,
            )
            return

        command = payload.get("command")
        if not isinstance(command, str) or not command.strip():
            self._send_json(
                {"error": "bad_request", "message": "Field 'command' wajib diisi"},
                400,
            )
            return

        requested_cwd = payload.get("cwd")
        cwd = None
        if isinstance(requested_cwd, str) and requested_cwd.strip():
            candidate = os.path.expanduser(requested_cwd.strip())
            if os.path.isdir(candidate):
                cwd = candidate

        _log("exec: {}".format(command[:160]))

        try:
            completed = subprocess.run(
                command,
                shell=True,
                cwd=cwd,
                timeout=COMMAND_TIMEOUT,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
                text=True,
                errors="replace",
                env=dict(os.environ, TERM="dumb", PAGER="cat"),
            )
            exit_code = completed.returncode
            stdout = completed.stdout or ""
            stderr = completed.stderr or ""
        except subprocess.TimeoutExpired:
            exit_code = 124
            stdout = ""
            stderr = "Perintah melebihi batas waktu {} detik".format(COMMAND_TIMEOUT)
        except OSError as error:
            exit_code = 126
            stdout = ""
            stderr = "Gagal menjalankan perintah: {}".format(error)

        self._send_json({
            "exit_code": exit_code,
            "stdout": _clip(stdout, MAX_STDOUT),
            "stderr": _clip(stderr, MAX_STDERR),
            "cwd": cwd or os.getcwd(),
        })

    def log_message(self, fmt, *args):
        # Ringkas: kirim ke stderr (masuk ke ~/.hihu-logs/shell_bridge.log)
        _log("%s - %s" % (self.address_string(), fmt % args))


def main():
    server = ThreadingHTTPServer((HOST, PORT), BridgeHandler)
    server.daemon_threads = True
    _log("shell bridge siap di http://{}:{} (stdout<= {}, stderr<= {})".format(
        HOST, PORT, MAX_STDOUT, MAX_STDERR))
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        _log("dihentikan (Ctrl+C)")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()