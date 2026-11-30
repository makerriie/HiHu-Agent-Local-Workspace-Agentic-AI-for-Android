#!/data/data/com.termux/files/usr/bin/bash
# Menyalakan layanan lokal HiHu Agent: 9Router (port 20128) + shell bridge (port 8643).
# Aman dijalankan berulang: proses yang sudah hidup tidak diduplikasi.

set -u

HOME_DIR="$HOME"
LOG_DIR="$HOME_DIR/.hihu-logs"
ROUTER_LOG="$LOG_DIR/9router.log"
BRIDGE_LOG="$LOG_DIR/shell_bridge.log"
BRIDGE_KEY="${BRIDGE_KEY:-}"
export BRIDGE_KEY

if [ -z "$BRIDGE_KEY" ]; then
    echo "BRIDGE_KEY belum diset. Ekspor token dulu, misal: export BRIDGE_KEY=<token-acak>" >&2
    exit 2
fi

mkdir -p "$LOG_DIR"

echo "[$(date '+%Y-%m-%d %H:%M:%S')] start-hihu-services: mulai"

# Cek proses nyata, bukan sembarang baris perintah yang memuat pola yang sama
# (shell pembungkus / pgrep / skrip ini sendiri sering ikut ter-match pgrep -f).
hihu_running() {
    local pattern="$1" pid comm args
    for pid in $(pgrep -f "$pattern" 2>/dev/null); do
        [ "$pid" = "$$" ] && continue
        comm=$(cat "/proc/$pid/comm" 2>/dev/null || echo "")
        case "$comm" in
            bash|sh|dash|zsh|pgrep|grep|awk|sed) continue ;;
        esac
        args=$(tr '\0' ' ' <"/proc/$pid/cmdline" 2>/dev/null || echo "")
        case "$args" in
            *start-hihu-services*|*pgrep*) continue ;;
        esac
        echo "$pid"
        return 0
    done
    return 1
}

# 1) Tahan agar Android tidak membunuh proses latar belakang.
if command -v termux-wake-lock >/dev/null 2>&1; then
    termux-wake-lock >/dev/null 2>&1 && echo "  wake-lock: aktif"
else
    echo "  wake-lock: termux-api tidak terpasang, dilewati"
fi

# 2) 9Router (port 20128) — hanya bila belum berjalan.
ROUTER_PID=$(hihu_running "9router" || true)
if [ -n "$ROUTER_PID" ]; then
    echo "  9router: sudah berjalan (pid $ROUTER_PID)"
elif command -v 9router >/dev/null 2>&1; then
    echo "  9router: dinyalakan di latar belakang..."
    nohup 9router -p 20128 -n --skip-update >>"$ROUTER_LOG" 2>&1 &
    sleep 1
else
    echo "  9router: perintah tidak ditemukan (lewati)"
fi

# 3) Shell bridge (port 8643) — hanya bila belum berjalan.
BRIDGE_PID=$(hihu_running "shell_bridge.py" || true)
if [ -n "$BRIDGE_PID" ]; then
    echo "  shell_bridge: sudah berjalan (pid $BRIDGE_PID)"
elif [ -f "$HOME_DIR/shell_bridge.py" ]; then
    echo "  shell_bridge: dinyalakan di latar belakang..."
    nohup env BRIDGE_KEY="$BRIDGE_KEY" python3 "$HOME_DIR/shell_bridge.py" >>"$BRIDGE_LOG" 2>&1 &
    sleep 1
else
    echo "  shell_bridge: $HOME_DIR/shell_bridge.py tidak ada (lewati)"
fi

# 4) Tunggu port siap, laporkan status akhir.
wait_http() {
    local url="$1" name="$2" tries="${3:-20}" i=0
    while [ "$i" -lt "$tries" ]; do
        if curl -s -o /dev/null --max-time 2 "$url"; then
            echo "  $name: siap"
            return 0
        fi
        i=$((i + 1))
        sleep 1
    done
    echo "  $name: BELUM merespons (cek $LOG_DIR)"
    return 1
}

wait_http "http://127.0.0.1:20128/api/health" "9router  :20128" 20
curl -s -o /dev/null --max-time 2 -H "Authorization: Bearer $BRIDGE_KEY" \
    "http://127.0.0.1:8643/health" \
    && echo "  bridge   :8643 siap" \
    || echo "  bridge   :8643 BELUM merespons (cek $BRIDGE_LOG)"

echo "[$(date '+%Y-%m-%d %H:%M:%S')] start-hihu-services: selesai"