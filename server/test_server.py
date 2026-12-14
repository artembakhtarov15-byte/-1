import socket
import threading
import time
import urllib.request
from server import Handler, DB_PATH
from http.server import ThreadingHTTPServer


def test_health_and_report():
    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    port = server.server_address[1]

    with urllib.request.urlopen(f"http://127.0.0.1:{port}/health") as response:
        assert response.status == 200

    request = urllib.request.Request(
        f"http://127.0.0.1:{port}/api/reports",
        data=b'{"app_version":"0.3.2","report_type":"crash","message":"test"}',
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(request) as response:
        assert response.status == 201

    server.shutdown()
