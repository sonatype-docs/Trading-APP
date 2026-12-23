#!/usr/bin/env bash
set -euo pipefail

CREDS_FILE="$HOME/.btclab_accounts.json"
WINEPREFIX="${WINEPREFIX:-$HOME/Library/Application Support/net.metaquotes.wine.metatrader5}"
export WINEPREFIX
WINE_BIN="/Applications/MetaTrader 5.app/Contents/SharedSupport/wine/bin/wine"
SRC_MT5="$WINEPREFIX/drive_c/Program Files/MetaTrader 5"
READERS_DIR="$WINEPREFIX/drive_c/btclab_mt5_readers"

if [[ ! -f "$CREDS_FILE" ]]; then
  echo "Missing $CREDS_FILE"
  exit 1
fi

chmod 600 "$CREDS_FILE"
mkdir -p "$READERS_DIR"

python3 - "$CREDS_FILE" "$SRC_MT5" "$READERS_DIR" <<'PY'
import json, os, shutil, subprocess, sys, time

creds_path, src_mt5, readers_dir = sys.argv[1:4]
wine_bin = "/Applications/MetaTrader 5.app/Contents/SharedSupport/wine/bin/wine"
cfg = json.load(open(creds_path))
followers = cfg.get("followers", [])
launched = 0

for f in followers:
    slot = str(f.get("slot", "")).strip()
    login = str(f.get("login", "")).strip()
    pw = str(f.get("investorPassword", "")).strip()
    server = str(f.get("server", "FundingPips-SIM1")).strip()
    if not f.get("enabled", True):
        print(f"SKIP {slot}: disabled")
        continue
    if not slot or not login or not pw or "PUT_" in login or "PUT_" in pw:
        print(f"SKIP {slot}: fill in login and investorPassword in {creds_path}")
        continue

    dst = os.path.join(readers_dir, slot)
    os.makedirs(os.path.join(dst, "MQL5", "Experts"), exist_ok=True)
    os.makedirs(os.path.join(dst, "Config"), exist_ok=True)

    # Copy terminal binary + minimal DLLs/folders once
    for name in ("terminal64.exe",):
        s_file = os.path.join(src_mt5, name)
        d_file = os.path.join(dst, name)
        if not os.path.exists(d_file):
            shutil.copy2(s_file, d_file)

    # Copy broker server config so FundingPips-SIM1 is immediately known
    src_cfg = os.path.join(src_mt5, "Config", "servers.dat")
    if os.path.exists(src_cfg):
        shutil.copy2(src_cfg, os.path.join(dst, "Config", "servers.dat"))

    # Copy read-only AccountStateExporter.ex5
    ex5_src = os.path.join(src_mt5, "MQL5", "Experts", "AccountStateExporter.ex5")
    shutil.copy2(ex5_src, os.path.join(dst, "MQL5", "Experts", "AccountStateExporter.ex5"))

    # Write minimal .set file for this slot
    set_path = os.path.join(dst, "MQL5", "Presets", f"exporter_{slot}.set")
    os.makedirs(os.path.dirname(set_path), exist_ok=True)
    with open(set_path, "wb") as sf:
        sf.write(f"InpAccountSlot={slot}\r\nInpIntervalMs=1000\r\n".encode("utf-16-le"))

    # Write UTF-16 startup.ini (read-only portable mode, minimal RAM)
    ini_path = os.path.join(dst, "startup.ini")
    ini_txt = (
        "[Common]\r\n"
        f"Login={login}\r\n"
        f"Password={pw}\r\n"
        f"Server={server}\r\n"
        "AutoConfiguration=false\r\n"
        "EnableNews=false\r\n"
        "ProxyEnable=false\r\n"
        "KeepPrivate=1\r\n"
        "[Charts]\r\n"
        "MaxBars=500\r\n"
        "[Experts]\r\n"
        "AllowLiveTrading=0\r\n"
        "AllowDllImport=0\r\n"
        "Enabled=1\r\n"
        "[StartUp]\r\n"
        "Expert=AccountStateExporter\r\n"
        f"ExpertParameters=exporter_{slot}.set\r\n"
        "Symbol=NDX100\r\n"
        "Period=M15\r\n"
    )
    with open(ini_path, "wb") as inf:
        inf.write(b"\xff\xfe" + ini_txt.encode("utf-16-le"))

    win_exe = f"C:\\btclab_mt5_readers\\{slot}\\terminal64.exe"
    win_ini = f"C:\\btclab_mt5_readers\\{slot}\\startup.ini"
    print(f"LAUNCHING read-only reader [{slot}] -> {server} / {login}")
    subprocess.Popen(
        [wine_bin, win_exe, "/portable", f"/config:{win_ini}"],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
        start_new_session=True,
    )
    launched += 1
    time.sleep(2)

print(f"DONE: launched {launched} read-only MT5 reader(s).")
PY
