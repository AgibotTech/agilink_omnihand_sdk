#!/usr/bin/env bash
# Configure PEAK USB adapters for SocketCAN using the kernel peak_usb driver.
# Close SDK/can-utils sessions before changing the driver or bit timing.
set -euo pipefail

usage() {
    cat <<'EOF'
Usage:
  ./switch_pcan_mode.sh status
  sudo ./switch_pcan_mode.sh socketcan [can0 can1 ...] [--data-sample-point 0.8]

Linux uses SocketCAN; no PCAN-Basic library or character driver is needed.
The kernel peak_usb driver is loaded and PEAK interfaces are configured at:
  nominal 1 Mbps @80%, data 5 Mbps @75% (use --data-sample-point 0.8 for O12).
With no interface arguments, all PEAK USB CAN interfaces are configured.
The driver switch affects all PEAK USB adapters; HCAN/ZLG interfaces are untouched.
No processes are killed and no persistent module blacklist is changed.
EOF
}

fail() { echo "Error: $*" >&2; exit 1; }
loaded() { [[ -d "/sys/module/$1" ]]; }

peak_interfaces() {
    local path driver
    for path in /sys/class/net/*; do
        [[ -e "$path/device/driver" ]] || continue
        driver=$(basename "$(readlink -f "$path/device/driver")")
        case "$driver" in
            peak_usb|pcan) basename "$path" ;;
        esac
    done
}

status() {
    local module iface
    for module in pcan peak_usb; do
        if loaded "$module"; then echo "$module: loaded"; else echo "$module: not loaded"; fi
    done
    echo 'PEAK SocketCAN interfaces:'
    while IFS= read -r iface; do
        command -v ip >/dev/null && ip -details link show dev "$iface"
    done < <(peak_interfaces)
    return 0
}

require_module() {
    modinfo "$1" >/dev/null 2>&1 || {
        fail "Module $1 is unavailable; no driver has been unloaded."
    }
}

settle_devices() {
    if command -v udevadm >/dev/null; then udevadm settle --timeout=10; fi
}

main() {
    local mode=${1:-status}
    case "$mode" in
        status) [[ $# -le 1 ]] || fail 'status takes no arguments'; status; return ;;
        -h|--help|help) usage; return ;;
        socketcan) ;;
        basic|pcan) fail 'PCAN-Basic is no longer used on Linux; run socketcan instead.' ;;
        *) usage >&2; fail "Unknown mode: $mode" ;;
    esac
    shift
    [[ $(uname -s) == Linux ]] || fail 'Mode switching is Linux-only.'
    [[ $EUID -eq 0 ]] || fail 'Run this command with sudo.'
    command -v modprobe >/dev/null || fail 'Install kmod (modprobe/modinfo).'
    command -v ip >/dev/null || fail 'Install iproute2.'
    local iface sample_point=0.75
    local -a requested=() available=()
    while [[ $# -gt 0 ]]; do
        case "$1" in
            --data-sample-point)
                [[ $# -ge 2 ]] || fail 'Missing data sample point.'
                case "$2" in 0.75|0.8|0.80|0.8125) sample_point=$2 ;;
                    *) fail 'Supported data sample points: 0.75 or 0.8.' ;; esac
                shift 2 ;;
            -*) fail "Unknown option: $1" ;;
            *) [[ "$1" =~ ^[a-zA-Z0-9_.-]+$ ]] || fail 'Invalid interface name.'
                requested+=("$1"); shift ;;
        esac
    done
    require_module peak_usb
    # Reject existing interfaces from other adapters before changing any driver.
    for iface in "${requested[@]}"; do
        if [[ -e "/sys/class/net/$iface" ]] && ! peak_interfaces | grep -Fxq "$iface"; then
            fail "$iface is not a PEAK USB interface."
        fi
    done
    if loaded pcan; then
        while IFS= read -r iface; do ip link set dev "$iface" down; done < <(peak_interfaces)
        modprobe -r pcan || fail 'pcan is busy; close PCAN-Basic sessions and retry.'
    fi
    if ! modprobe peak_usb; then
        modprobe pcan || true
        fail 'Cannot load peak_usb; attempted to restore pcan.'
    fi
    settle_devices
    mapfile -t available < <(peak_interfaces)
    [[ ${#available[@]} -gt 0 ]] || fail 'No PEAK SocketCAN interfaces found; check hardware/kernel support.'
    if [[ ${#requested[@]} -eq 0 ]]; then requested=("${available[@]}"); fi
    # Validate every requested interface before configuring any of them.
    for iface in "${requested[@]}"; do
        printf '%s\n' "${available[@]}" | grep -Fxq "$iface" || fail "No PEAK USB interface named $iface."
    done
    for iface in "${requested[@]}"; do
        ip link set dev "$iface" down
        ip link set dev "$iface" type can bitrate 1000000 sample-point 0.8 \
            dbitrate 5000000 dsample-point "$sample_point" fd on
        ip link set dev "$iface" up
        ip -details link show dev "$iface"
    done
    echo 'SocketCAN mode ready. Use DeviceContext::socket_can with the interface name.'
}

main "$@"
