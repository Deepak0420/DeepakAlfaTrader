"""Zero-dependency Python Strategy Bridge Server for DeepakAlfaTrader Android.
Run: python bridge_server.py
Connect from Android app: http://<YOUR_PC_OR_TERMUX_IP>:8765
"""
import json
from http.server import BaseHTTPRequestHandler, HTTPServer
from strategy_engine import analyze_candles


class StrategyBridgeHandler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == "/health":
            self._send_json(200, {"status": "ok", "engine": "DeepakAlfaTrader Python Bridge"})
        else:
            self._send_json(404, {"error": "Not found"})

    def do_POST(self):
        if self.path != "/analyze":
            self._send_json(404, {"error": "Use POST /analyze"})
            return
        try:
            length = int(self.headers.get("Content-Length", "0"))
            raw = self.rfile.read(length).decode("utf-8")
            payload = json.loads(raw)
            candles = payload.get("candles", [])
            result = analyze_candles(candles)
            self._send_json(200, result)
        except Exception as exc:
            self._send_json(400, {"error": str(exc)})

    def _send_json(self, code: int, obj: dict):
        data = json.dumps(obj).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)


def run(host: str = "0.0.0.0", port: int = 8765):
    server = HTTPServer((host, port), StrategyBridgeHandler)
    print(f"DeepakAlfaTrader Python Strategy Bridge running on http://{host}:{port}")
    server.serve_forever()


if __name__ == "__main__":
    run()
