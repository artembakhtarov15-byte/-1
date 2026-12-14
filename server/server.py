import json
import sqlite3
import threading
import os
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlparse

HOST = "0.0.0.0"
PORT = 8080
DB_PATH = Path(__file__).with_name("crash_reports.sqlite3")
RATE_LIMIT = int(os.getenv("CRASH_REPORT_RATE_LIMIT", "30"))
REPORT_TOKEN = os.getenv("CRASH_REPORT_TOKEN", "")
RATE_WINDOW = {}


def init_db():
    with sqlite3.connect(DB_PATH) as db:
        db.execute(
            """
            CREATE TABLE IF NOT EXISTS crash_reports (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                received_at TEXT NOT NULL,
                app_version TEXT,
                android_version TEXT,
                report_type TEXT,
                message TEXT,
                stack TEXT,
                source_ip TEXT
            )
            """
        )


init_db()


class Handler(BaseHTTPRequestHandler):
    server_version = "GoblinCrashReporter/1.0"

    def send_json(self, status, payload):
        data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(data)

    def do_OPTIONS(self):
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.send_header("Access-Control-Allow-Methods", "POST, OPTIONS")
        self.end_headers()

    def do_GET(self):
        if urlparse(self.path).path == "/health":
            self.send_json(200, {"status": "ok"})
            return
        self.send_json(404, {"error": "not found"})

    def do_POST(self):
        if urlparse(self.path).path != "/api/reports":
            self.send_json(404, {"error": "not found"})
            return

        if REPORT_TOKEN:
            authorization = self.headers.get("Authorization", "")
            if authorization != f"Bearer {REPORT_TOKEN}":
                self.send_json(401, {"error": "unauthorized"})
                return

        key = self.headers.get("X-Forwarded-For", self.client_address[0])
        now = time.monotonic()
        timestamps = [item for item in RATE_WINDOW.get(key, []) if now - item < 60]
        if len(timestamps) >= RATE_LIMIT:
            self.send_json(429, {"error": "rate limit"})
            return
        timestamps.append(now)
        RATE_WINDOW[key] = timestamps

        length = min(int(self.headers.get("Content-Length", "0")), 64 * 1024)
        try:
            body = json.loads(self.rfile.read(length).decode("utf-8"))
        except (json.JSONDecodeError, UnicodeDecodeError):
            self.send_json(400, {"error": "invalid JSON"})
            return

        allowed = {"app_version", "android_version", "report_type", "message", "stack"}
        clean = {key: str(body.get(key, ""))[:8000] for key in allowed}
        clean["report_type"] = clean["report_type"][:64]
        clean["app_version"] = clean["app_version"][:32]
        clean["android_version"] = clean["android_version"][:32]

        import datetime

        with sqlite3.connect(DB_PATH) as db:
            cursor = db.execute(
                """
                INSERT INTO crash_reports
                (received_at, app_version, android_version, report_type, message, stack, source_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    datetime.datetime.now(datetime.timezone.utc).isoformat(),
                    clean["app_version"],
                    clean["android_version"],
                    clean["report_type"],
                    clean["message"],
                    clean["stack"],
                    "[hidden]",
                ),
            )
        self.send_json(201, {"id": cursor.lastrowid, "status": "stored"})

    def log_message(self, format, *args):
        return


if __name__ == "__main__":
    threading.Thread(target=init_db, daemon=True).start()
    ThreadingHTTPServer((HOST, PORT), Handler).serve_forever()
