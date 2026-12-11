#!/usr/bin/env python3
"""
Lightweight local HTTP bridge for BTC Lab <-> MetaTrader 5 (Mac/Wine).
Reads MQL5/Files/btc_lab_mt5_state.json and writes MQL5/Files/btc_lab_mt5_cmd.json.
"""
import json
import os
import time
import uuid
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

MT5_FILES_DIR = os.path.expanduser(
    "~/Library/Application Support/net.metaquotes.wine.metatrader5/drive_c/Program Files/MetaTrader 5/MQL5/Files"
)
STATE_FILE = os.path.join(MT5_FILES_DIR, "btc_lab_mt5_state.json")
CMD_FILE = os.path.join(MT5_FILES_DIR, "btc_lab_mt5_cmd.json")
RES_FILE = os.path.join(MT5_FILES_DIR, "btc_lab_mt5_cmd_result.json")
PORT = int(os.environ.get("MT5_BRIDGE_PORT", "8095"))
AUTH_TOKEN = os.environ.get("MT5_BRIDGE_TOKEN", "").strip()


class BridgeHandler(BaseHTTPRequestHandler):
    def _send(self, code: int, payload: dict):
        body = json.dumps(payload).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _authorized(self) -> bool:
        if not AUTH_TOKEN:
            return True
        return self.headers.get("auth-token", "").strip() == AUTH_TOKEN

    def do_GET(self):
        if not self._authorized():
            return self._send(401, {"message": "Invalid bridge token"})
        if self.path.startswith("/mt5/health"):
            exists = os.path.exists(STATE_FILE)
            age_sec = (time.time() - os.path.getmtime(STATE_FILE)) if exists else None
            algo_on = False
            connected = False
            if exists:
                try:
                    with open(STATE_FILE, "r", encoding="utf-8", errors="replace") as f:
                        st = json.loads(f.read())
                    acc = st.get("account") or {}
                    algo_on = bool(st.get("algoTradingEnabled", acc.get("tradeAllowed", False)))
                    connected = bool(st.get("terminalConnected", bool(acc)))
                except Exception:
                    pass
            healthy = bool(exists and age_sec is not None and age_sec <= 60.0 and algo_on and connected)
            return self._send(200 if healthy else 503, {
                "healthy": healthy,
                "bridgeOnline": True,
                "stateFileExists": exists,
                "stateAgeSeconds": round(age_sec, 1) if age_sec is not None else None,
                "algoTradingEnabled": algo_on,
                "terminalConnected": connected,
                "serverTimeMs": int(time.time() * 1000)
            })
        if self.path.startswith("/mt5/state"):
            if not os.path.exists(STATE_FILE):
                return self._send(503, {"message": "MT5 EA state file not found. Attach BtcLabMt5Bridge EA to any MT5 chart with Algo Trading ON."})
            try:
                with open(STATE_FILE, "r", encoding="utf-8", errors="replace") as f:
                    raw = f.read().strip()
                data = json.loads(raw)
                return self._send(200, data)
            except Exception as e:
                return self._send(500, {"message": f"Failed reading MT5 state: {e}"})
        if self.path.startswith("/mt5/candles"):
            qs = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
            sym = str(qs.get("symbol", [""])[0]).upper()
            step_min = int(qs.get("step", ["1"])[0] or 1)
            limit = min(1500, max(1, int(qs.get("limit", ["1500"])[0] or 1500)))
            if sym not in {"BTCUSD", "XAUUSD", "XAGUSD", "NDX100", "SPX500"} or step_min != 1:
                return self._send(400, {"message": "Unsupported MT5 symbol or interval"})
            ea_file = os.path.join(MT5_FILES_DIR, f"btc_lab_mt5_candles_{sym}.json")
            if not os.path.exists(ea_file) or time.time() - os.path.getmtime(ea_file) > 90.0:
                return self._send(503, {"message": "FundingPips MT5 M1 feed is not fresh"})
            try:
                with open(ea_file, "r", encoding="utf-8") as f:
                    data = json.load(f)
                bars = data.get("bars") or []
                if data.get("server") != "FundingPips-SIM1" or data.get("symbol") != sym or data.get("offsetHours") not in (2, 3) or not bars:
                    raise ValueError("Invalid MT5 candle snapshot")
                times = [int(bar["openMs"]) for bar in bars]
                if any(t % 60000 for t in times) or any(b <= a for a, b in zip(times, times[1:])):
                    raise ValueError("MT5 candle timestamps are not ordered M1 bars")
                live_bar = None
                live_file = os.path.join(MT5_FILES_DIR, f"btc_lab_mt5_live_{sym}.json")
                if os.path.exists(live_file) and time.time() - os.path.getmtime(live_file) <= 15.0:
                    with open(live_file, "r", encoding="utf-8") as f:
                        live_bar = json.load(f)
                return self._send(200, {"symbol": sym, "step": 1, "source": "mt5_ea", "server": data["server"], "bars": bars[-limit:], "liveBar": live_bar})
            except Exception as e:
                return self._send(503, {"message": f"FundingPips MT5 M1 feed invalid: {e}"})
        return self._send(404, {"message": "Not found"})

    def do_POST(self):
        if not self._authorized():
            return self._send(401, {"message": "Invalid bridge token"})
        if self.path.startswith("/mt5/trade"):
            length = int(self.headers.get("Content-Length", "0"))
            raw = self.rfile.read(length).decode("utf-8")
            try:
                req = json.loads(raw)
            except Exception:
                return self._send(400, {"message": "Invalid JSON"})
            cmd_id = uuid.uuid4().hex[:10]
            req["cmdId"] = cmd_id
            try:
                if os.path.exists(RES_FILE):
                    os.remove(RES_FILE)
                with open(CMD_FILE, "w", encoding="utf-8") as f:
                    json.dump(req, f, separators=(",", ":"))
                deadline = time.time() + 5.0
                while time.time() < deadline:
                    if os.path.exists(RES_FILE):
                        with open(RES_FILE, "r", encoding="utf-8", errors="replace") as rf:
                            res = json.loads(rf.read())
                        if res.get("cmdId") == cmd_id:
                            return self._send(200 if res.get("ok") else 400, res)
                    time.sleep(0.1)
                return self._send(504, {"message": "Timed out waiting for BtcLabMt5Bridge EA to execute command."})
            except Exception as e:
                return self._send(500, {"message": str(e)})
        return self._send(404, {"message": "Not found"})

    def log_message(self, format, *args):
        pass


if __name__ == "__main__":
    os.makedirs(MT5_FILES_DIR, exist_ok=True)
    server = ThreadingHTTPServer(("0.0.0.0", PORT), BridgeHandler)
    print(f"MT5 Local Bridge listening on http://0.0.0.0:{PORT} -> {MT5_FILES_DIR}", flush=True)
    server.serve_forever()
