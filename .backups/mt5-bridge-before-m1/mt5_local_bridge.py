#!/usr/bin/env python3
"""
Lightweight local HTTP bridge for BTC Lab <-> MetaTrader 5 (Mac/Wine).
Reads MQL5/Files/btc_lab_mt5_state.json and writes MQL5/Files/btc_lab_mt5_cmd.json.
"""
import json
import lzma
import os
import struct
import time
import urllib.parse
import urllib.request
import uuid
from datetime import datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

_CANDLE_CACHE = {}

MT5_FILES_DIR = os.path.expanduser(
    "~/Library/Application Support/net.metaquotes.wine.metatrader5/drive_c/Program Files/MetaTrader 5/MQL5/Files"
)
STATE_FILE = os.path.join(MT5_FILES_DIR, "btc_lab_mt5_state.json")
CMD_FILE = os.path.join(MT5_FILES_DIR, "btc_lab_mt5_cmd.json")
RES_FILE = os.path.join(MT5_FILES_DIR, "btc_lab_mt5_cmd_result.json")
AUTO_CFG_FILE = os.path.expanduser("~/bin/btclab_auto_config.json")
AUTO_STATE_FILE = os.path.expanduser("~/bin/btclab_auto_state.json")
PORT = int(os.environ.get("MT5_BRIDGE_PORT", "8095"))
AUTH_TOKEN = os.environ.get("MT5_BRIDGE_TOKEN", "").strip()
GEMINI_KEY_FILE = os.path.expanduser("~/.btclab_gemini_key")


def get_gemini_key() -> str:
    env_k = os.environ.get("GEMINI_API_KEY", "").strip()
    if env_k:
        return env_k
    if os.path.exists(GEMINI_KEY_FILE):
        try:
            with open(GEMINI_KEY_FILE, "r", encoding="utf-8") as f:
                return f.read().strip()
        except Exception:
            pass
    return ""


def call_gemini(prompt: str, max_tokens: int = 1200) -> str:
    key = get_gemini_key()
    if not key:
        return ""
    url = f"https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key={urllib.parse.quote(key)}"
    body = json.dumps({
        "contents": [{"parts": [{"text": prompt}]}],
        "generationConfig": {"temperature": 0.25, "maxOutputTokens": max_tokens},
    }).encode("utf-8")
    req = urllib.request.Request(url, data=body, headers={"Content-Type": "application/json"}, method="POST")
    with urllib.request.urlopen(req, timeout=20) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    cands = data.get("candidates") or []
    if not cands:
        return ""
    parts = (cands[0].get("content") or {}).get("parts") or []
    return "".join(str(p.get("text", "")) for p in parts).strip()


def local_audit_matrix(payload: dict) -> str:
    cands = payload.get("candidates") or []
    source = str(payload.get("source") or "Matrix")
    if not cands:
        return "No candidates provided to audit."
    lines = [f"Walk-Forward Overfit & Winner Audit ({source}, {len(cands)} finalists):"]
    best = None
    best_score = -1e9
    for c in cands[:8]:
        name = str(c.get("name") or "Preset")
        tr_pf = float(c.get("trainPf", 0) or 0)
        va_pf = float(c.get("valPf", 0) or 0)
        ho_pf = float(c.get("holdPf", 0) or 0)
        all_pf = float(c.get("allPf", 0) or 0)
        all_pnl = float(c.get("allPnl", 0) or 0)
        dd = float(c.get("dd", 0) or 0)
        trades = int(c.get("trades", 0) or 0)
        flags = []
        if trades < 40:
            flags.append("LOW_SAMPLE")
        if tr_pf > 1.3 and ho_pf < 1.0:
            flags.append("OVERFIT_DECAY")
        if dd > 0 and all_pnl > 0 and (all_pnl / dd) < 2.0:
            flags.append("HIGH_DD")
        if va_pf >= 1.15 and ho_pf >= 1.05 and trades >= 40:
            flags.append("ROBUST")
        rob_score = min(va_pf, ho_pf) * 100.0 + (all_pnl / max(100.0, dd)) * 10.0 - (25.0 if "OVERFIT_DECAY" in flags else 0.0)
        if rob_score > best_score:
            best_score = rob_score
            best = (name, all_pnl, all_pf, va_pf, ho_pf, dd, trades, flags)
        tag = ", ".join(flags) if flags else "NEUTRAL"
        lines.append(f"• {name}: Net ${all_pnl:.0f} | PF {all_pf:.2f} (Val {va_pf:.2f} / Hold {ho_pf:.2f}) | DD ${dd:.0f} | {trades} trd [{tag}]")
    if best:
        lines.append("")
        lines.append(f"Top Out-of-Sample Pick: {best[0]} (Val PF {best[3]:.2f}, Hold PF {best[4]:.2f}, DD ${best[5]:.0f}).")
    return "\n".join(lines)


def local_generate_pine(prompt_text: str) -> str:
    low = prompt_text.lower()
    import re
    m_ema = re.search(r"(\d+)\s*ema|ema\s*\(?(\d+)\)?", low)
    ema_len = int(m_ema.group(1) or m_ema.group(2)) if m_ema else 200
    m_rr = re.search(r"(\d+(?:\.\d+)?)\s*r\b", low)
    rr_val = float(m_rr.group(1)) if m_rr else 3.0
    m_be = re.search(r"be\s*(?:at)?\s*(\d+(?:\.\d+)?)\s*r", low)
    be_r = float(m_be.group(1)) if m_be else 1.5
    use_sweep = "sweep" in low
    title = "AI Sweep EMA Strategy" if use_sweep else "AI Trend Pullback Strategy"
    if use_sweep:
        return f"""// This Pine Script® code is subject to the terms of the Mozilla Public License 2.0 at https://mozilla.org/MPL/2.0/
//@version=6
strategy("{title}", overlay=true, initial_capital=100000, currency=currency.USDT, commission_type=strategy.commission.percent, commission_value=0.02, default_qty_type=strategy.fixed)

emaLen   = input.int({ema_len}, "Trend EMA Length", minval=10)
tpRr     = input.float({rr_val}, "Take Profit (RR)", minval=0.5, step=0.5)
beR      = input.float({be_r}, "Breakeven Trigger (R)", minval=0.0, step=0.5)
riskUsdt = input.float(100.0, "Fixed Risk (USDT)", minval=1.0)

emaVal = ta.ema(close, emaLen)
plot(emaVal, "Trend EMA", color=color.new(#a855f7, 0), linewidth=2)

bool sweepHighInside = high > high[1] and close <= high[1] and close >= low[1]
bool sweepLowInside  = low < low[1] and close >= low[1] and close <= high[1]

var float activeStop = na
var float activeTp   = na
var bool  beLocked   = false

if strategy.position_size != 0
    float fillPx = strategy.opentrades.entry_price(0)
    float initR  = math.abs(fillPx - activeStop)
    if beR > 0 and not beLocked and strategy.opentrades.entry_bar_index(0) < bar_index and initR > 0
        if strategy.position_size > 0 ? high >= fillPx + initR * beR : low <= fillPx - initR * beR
            beLocked := true
    strategy.exit("X-SW", from_entry=strategy.position_size > 0 ? "AI-BUY" : "AI-SELL", stop=beLocked ? fillPx : activeStop, limit=activeTp, comment_profit="TP", comment_loss=beLocked ? "BE" : "SL")
else
    beLocked := false

if strategy.position_size == 0
    if close < emaVal and sweepHighInside
        float slPx = high
        float riskPts = math.abs(slPx - low)
        if riskPts > syminfo.mintick
            activeStop := slPx
            activeTp := low - riskPts * tpRr
            strategy.entry("AI-SELL", strategy.short, qty=riskUsdt / riskPts, stop=low)
    else if close > emaVal and sweepLowInside
        float slPx = low
        float riskPts = math.abs(high - slPx)
        if riskPts > syminfo.mintick
            activeStop := slPx
            activeTp := high + riskPts * tpRr
            strategy.entry("AI-BUY", strategy.long, qty=riskUsdt / riskPts, stop=high)
"""
    return f"""// This Pine Script® code is subject to the terms of the Mozilla Public License 2.0 at https://mozilla.org/MPL/2.0/
//@version=6
strategy("{title}", overlay=true, initial_capital=100000, currency=currency.USDT, commission_type=strategy.commission.percent, commission_value=0.02, default_qty_type=strategy.fixed)

emaLen   = input.int({ema_len}, "Trend EMA Length", minval=10)
atrLen   = input.int(14, "ATR Length", minval=2)
slAtr    = input.float(1.0, "SL (ATR)", minval=0.2, step=0.1)
tpRr     = input.float({rr_val}, "Take Profit (RR)", minval=0.5, step=0.5)
beR      = input.float({be_r}, "Breakeven Trigger (R)", minval=0.0, step=0.5)
riskUsdt = input.float(100.0, "Fixed Risk (USDT)", minval=1.0)

emaVal = ta.ema(close, emaLen)
atrVal = ta.atr(atrLen)
plot(emaVal, "Trend EMA", color=color.new(#00e5ff, 0), linewidth=2)

var float activeStop = na
var float activeTp   = na
var bool  beLocked   = false

if strategy.position_size != 0
    float fillPx = strategy.opentrades.entry_price(0)
    float initR  = math.abs(fillPx - activeStop)
    if beR > 0 and not beLocked and strategy.opentrades.entry_bar_index(0) < bar_index and initR > 0
        if strategy.position_size > 0 ? high >= fillPx + initR * beR : low <= fillPx - initR * beR
            beLocked := true
    strategy.exit("X-AI", from_entry=strategy.position_size > 0 ? "AI-BUY" : "AI-SELL", stop=beLocked ? fillPx : activeStop, limit=activeTp, comment_profit="TP", comment_loss=beLocked ? "BE" : "SL")
else
    beLocked := false

bool longCond  = close > emaVal and low <= emaVal and close > open
bool shortCond = close < emaVal and high >= emaVal and close < open

if strategy.position_size == 0 and not na(atrVal)
    float rPts = atrVal * slAtr
    if rPts > syminfo.mintick
        if longCond
            activeStop := close - rPts
            activeTp := close + rPts * tpRr
            strategy.entry("AI-BUY", strategy.long, qty=riskUsdt / rPts)
        else if shortCond
            activeStop := close + rPts
            activeTp := close - rPts * tpRr
            strategy.entry("AI-SELL", strategy.short, qty=riskUsdt / rPts)
"""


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
                data["stateAgeSec"] = int(max(0, time.time() - os.path.getmtime(STATE_FILE)))
                return self._send(200, data)
            except Exception as e:
                return self._send(500, {"message": f"Failed reading MT5 state: {e}"})
        if self.path.startswith("/mt5/auto/status"):
            cfg = {}
            st = {}
            try:
                if os.path.exists(AUTO_CFG_FILE):
                    with open(AUTO_CFG_FILE, "r", encoding="utf-8") as f:
                        cfg = json.load(f)
                    for r in cfg.get("runners", []):
                        sp = r.get("strategySpec") or {}
                        if r.get("strategyType") == "NO_WICK":
                            inp = sp.get("pineInputs") or {}
                            step = inp.get("nw_step", "5")
                            sym_tag = str(sp.get("symbol") or cfg.get("symbol", "BTCUSD")).upper()
                            hrs = str(inp.get("tradeHours", "1100-1500"))
                            if len(hrs) == 9 and "-" in hrs:
                                hrs = f"{hrs[:2]}:{hrs[2:4]}-{hrs[5:7]}:{hrs[7:9]}"
                            cap = inp.get("dailyMaxTrades", "3")
                            r["schedule"] = f"{sym_tag} • {step}m • {hrs} IST • {cap}/d"
                        else:
                            zs = [z.get("zone") for z in (sp.get("zoneSpecs") or []) if z.get("enabled", True)]
                            sym_tag = str(sp.get("symbol") or cfg.get("symbol", "BTCUSD")).upper()
                            r["schedule"] = f"{sym_tag} • Zones {','.join(zs) or 'B,C'} • 12:30–04:30 IST"
                if os.path.exists(AUTO_STATE_FILE):
                    with open(AUTO_STATE_FILE, "r", encoding="utf-8") as f:
                        st = json.load(f)
            except Exception as e:
                return self._send(500, {"message": f"Failed reading auto status: {e}"})
            return self._send(200, {"config": cfg, "state": st})
        if self.path.startswith("/mt5/ai/config"):
            return self._send(200, {"configured": bool(get_gemini_key())})
        if self.path.startswith("/mt5/candles"):
            qs = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
            sym = str(qs.get("symbol", ["BTCUSD"])[0]).upper()
            step_min = max(1, int(qs.get("step", ["1"])[0] or 1))
            limit = min(1500, max(50, int(qs.get("limit", ["500"])[0] or 500)))
            ea_file = os.path.join(MT5_FILES_DIR, f"btc_lab_mt5_candles_{sym}.json")
            if os.path.exists(ea_file) and (time.time() - os.path.getmtime(ea_file)) <= 90.0:
                try:
                    with open(ea_file, "r", encoding="utf-8", errors="replace") as f:
                        ea_data = json.load(f)
                    if isinstance(ea_data, dict) and ea_data.get("bars"):
                        return self._send(200, {"symbol": sym, "step": step_min, "source": "mt5_ea", "bars": ea_data["bars"][-limit:]})
                except Exception:
                    pass
            cache_key = (sym, step_min)
            cached = _CANDLE_CACHE.get(cache_key)
            if cached and (time.time() - cached["ts"]) < 15.0:
                return self._send(200, {"symbol": sym, "step": step_min, "source": cached["source"], "bars": cached["bars"][-limit:]})
            bars = []
            source = "binance"
            if "XAU" in sym or "NAS" in sym:
                duka_code = "XAUUSD" if "XAU" in sym else "USATECHIDXUSD"
                source = "dukascopy"
                now_utc = datetime.now(timezone.utc)
                hours_back = min(24 * 10, ((limit * step_min) // 60) + 24)
                cur_h = now_utc.replace(minute=0, second=0, microsecond=0) - timedelta(hours=hours_back)
                end_h = now_utc.replace(minute=0, second=0, microsecond=0)
                m1 = []
                while cur_h <= end_h:
                    url = f"https://datafeed.dukascopy.com/datafeed/{duka_code}/{cur_h.year:04d}/{cur_h.month - 1:02d}/{cur_h.day:02d}/{cur_h.hour:02d}h_candles_min_1.bi5"
                    try:
                        req = urllib.request.Request(url, headers={"User-Agent": "BtcLabBridge/1.0"})
                        with urllib.request.urlopen(req, timeout=5) as resp:
                            raw_b = resp.read()
                        if raw_b:
                            dec = lzma.decompress(raw_b)
                            base_ms = int(cur_h.timestamp() * 1000)
                            for off in range(0, len(dec) - 23, 24):
                                sec_off, o_i, c_i, l_i, h_i, _vol = struct.unpack(">5If", dec[off:off + 24])
                                oms = base_ms + sec_off * 1000
                                m1.append({"openMs": oms, "open": o_i / 1000.0, "high": h_i / 1000.0, "low": l_i / 1000.0, "close": c_i / 1000.0, "closeMs": oms + 59_999})
                    except Exception:
                        pass
                    cur_h += timedelta(hours=1)
                if step_min <= 1:
                    bars = m1[-limit:]
                else:
                    bms = step_min * 60_000
                    cur_b = None
                    cur_bar = None
                    for b in m1:
                        bk = (b["openMs"] // bms) * bms
                        if bk != cur_b:
                            if cur_bar:
                                bars.append(cur_bar)
                            cur_b = bk
                            cur_bar = {"openMs": bk, "open": b["open"], "high": b["high"], "low": b["low"], "close": b["close"], "closeMs": bk + bms - 1}
                        else:
                            cur_bar["high"] = max(cur_bar["high"], b["high"])
                            cur_bar["low"] = min(cur_bar["low"], b["low"])
                            cur_bar["close"] = b["close"]
                    if cur_bar:
                        bars.append(cur_bar)
                    bars = bars[-limit:]
            else:
                iv = {1: "1m", 3: "3m", 5: "5m", 15: "15m", 30: "30m", 60: "1h"}.get(step_min, "5m")
                url = f"https://api.binance.com/api/v3/klines?symbol=BTCUSDT&interval={iv}&limit={min(1000, limit)}"
                req = urllib.request.Request(url, headers={"User-Agent": "BtcLabBridge/1.0"})
                with urllib.request.urlopen(req, timeout=8) as resp:
                    rows = json.loads(resp.read().decode("utf-8"))
                bars = [{"openMs": int(r[0]), "open": float(r[1]), "high": float(r[2]), "low": float(r[3]), "close": float(r[4]), "closeMs": int(r[6])} for r in rows]
            _CANDLE_CACHE[cache_key] = {"ts": time.time(), "source": source, "bars": bars}
            return self._send(200, {"symbol": sym, "step": step_min, "source": source, "bars": bars[-limit:]})
        return self._send(404, {"message": "Not found"})

    def do_POST(self):
        if not self._authorized():
            return self._send(401, {"message": "Invalid bridge token"})
        if self.path.startswith("/mt5/ai/config"):
            length = int(self.headers.get("Content-Length", "0"))
            raw = self.rfile.read(length).decode("utf-8")
            try:
                patch = json.loads(raw)
                key = str(patch.get("apiKey", "")).strip()
                with open(GEMINI_KEY_FILE, "w", encoding="utf-8") as f:
                    f.write(key)
                os.chmod(GEMINI_KEY_FILE, 0o600)
                return self._send(200, {"ok": True, "configured": bool(key)})
            except Exception as e:
                return self._send(400, {"ok": False, "message": str(e)})
        if self.path.startswith("/mt5/ai/analyze"):
            length = int(self.headers.get("Content-Length", "0"))
            raw = self.rfile.read(length).decode("utf-8")
            try:
                req = json.loads(raw)
                task = str(req.get("task", "")).strip()
                payload = req.get("payload") or {}
                has_key = bool(get_gemini_key())
                if task == "audit_matrix":
                    if has_key:
                        prompt = (
                            "You are a quantitative BTCUSD strategy auditor. Evaluate these walk-forward candidates "
                            "(Train, Validation, Holdout PF, Net, DD, Trades). Identify curve-fit traps vs robust out-of-sample winners "
                            "and pick the #1 safest live candidate in 6 concise bullet points.\n"
                            + json.dumps(payload, indent=2)[:6000]
                        )
                        txt = call_gemini(prompt)
                        if txt:
                            return self._send(200, {"ok": True, "provider": "gemini", "text": txt})
                    return self._send(200, {"ok": True, "provider": "local-engine", "text": local_audit_matrix(payload)})
                if task == "generate_pine":
                    user_prompt = str(payload.get("prompt", "")).strip()
                    if has_key and user_prompt:
                        prompt = (
                            "Write a valid TradingView Pine Script v6 strategy (//@version=6) for BTCUSDT with fixed riskUsdt=100 input, "
                            "commission_value=0.02, and clean strategy.entry / strategy.exit calls. Return ONLY the Pine code block.\n"
                            f"Request: {user_prompt}"
                        )
                        txt = call_gemini(prompt, max_tokens=1800)
                        if txt:
                            code = txt.replace("```pine", "").replace("```pinescript", "").replace("```", "").strip()
                            return self._send(200, {"ok": True, "provider": "gemini", "pineCode": code, "text": "Generated via Gemini 2.5 Flash"})
                    code = local_generate_pine(user_prompt)
                    return self._send(200, {"ok": True, "provider": "local-engine", "pineCode": code, "text": "Generated via Local Pine v6 Builder"})
                return self._send(400, {"ok": False, "message": f"Unknown AI task: {task}"})
            except Exception as e:
                return self._send(500, {"ok": False, "message": str(e)})
        if self.path.startswith("/mt5/auto/config"):
            length = int(self.headers.get("Content-Length", "0"))
            raw = self.rfile.read(length).decode("utf-8")
            try:
                patch = json.loads(raw)
                cfg = {}
                if os.path.exists(AUTO_CFG_FILE):
                    with open(AUTO_CFG_FILE, "r", encoding="utf-8") as f:
                        cfg = json.load(f)
                for k in ("armed", "dryRun", "riskUsd", "syncRequestedAt", "strategySpec"):
                    if k in patch:
                        cfg[k] = patch[k]
                runners = cfg.get("runners")
                if not isinstance(runners, list):
                    runners = []
                if "strategySpecs" in patch and isinstance(patch["strategySpecs"], list):
                    for sp in patch["strategySpecs"]:
                        if not isinstance(sp, dict):
                            continue
                        rname = str(sp.get("name") or "Custom Strategy").strip()
                        rid = "".join(c.lower() if c.isalnum() else "_" for c in rname).strip("_")[:32] or "custom"
                        new_runner = {
                            "id": rid,
                            "name": rname,
                            "strategyType": sp.get("strategyType", "FOUR_ZONE"),
                            "enabled": True,
                            "dryRun": bool(patch.get("dryRun", cfg.get("dryRun", True))),
                            "riskUsd": float(patch.get("riskUsd", cfg.get("riskUsd", 10.0))),
                            "strategySpec": sp,
                        }
                        runners = [r for r in runners if r.get("id") != rid] + [new_runner]
                if "strategySpec" in patch and isinstance(patch["strategySpec"], dict):
                    sp = patch["strategySpec"]
                    rname = str(sp.get("name") or "Custom Strategy").strip()
                    rid = "".join(c.lower() if c.isalnum() else "_" for c in rname).strip("_")[:32] or "custom"
                    new_runner = {
                        "id": rid,
                        "name": rname,
                        "strategyType": sp.get("strategyType", "FOUR_ZONE"),
                        "enabled": True,
                        "dryRun": bool(patch.get("dryRun", cfg.get("dryRun", True))),
                        "riskUsd": float(patch.get("riskUsd", cfg.get("riskUsd", 10.0))),
                        "strategySpec": sp,
                    }
                    runners = [r for r in runners if r.get("id") != rid] + [new_runner]
                if "toggleRunner" in patch and isinstance(patch["toggleRunner"], dict):
                    tr = patch["toggleRunner"]
                    tid = tr.get("id")
                    for r in runners:
                        if r.get("id") == tid:
                            if "enabled" in tr:
                                r["enabled"] = bool(tr["enabled"])
                            if "dryRun" in tr:
                                r["dryRun"] = bool(tr["dryRun"])
                            if "riskUsd" in tr:
                                r["riskUsd"] = float(tr["riskUsd"])
                if "removeRunner" in patch:
                    rem_id = patch["removeRunner"]
                    runners = [r for r in runners if r.get("id") != rem_id]
                cfg["runners"] = runners
                tmp = AUTO_CFG_FILE + ".tmp"
                with open(tmp, "w", encoding="utf-8") as f:
                    json.dump(cfg, f, indent=2)
                os.replace(tmp, AUTO_CFG_FILE)
                return self._send(200, {"ok": True, "config": cfg})
            except Exception as e:
                return self._send(400, {"ok": False, "message": str(e)})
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
