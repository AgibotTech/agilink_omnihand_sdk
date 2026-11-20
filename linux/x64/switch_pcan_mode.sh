#!/usr/bin/env bash
# Switch PEAK USB adapters between PCAN-Basic (pcan character driver) and
# SocketCAN (kernel peak_usb). Close SDK/can-utils sessions before switching.
set -euo pipefail

usage() {
    cat <<'EOF'
Usage:
  ./switch_pcan_mode.sh status
  sudo ./switch_pcan_mode.sh basic
  sudo ./switch_pcan_mode.sh socketcan [can0 can1 ...] [--data-sample-point 0.8]

basic requires PEAK's pcan character-device driver installed for this kernel.
socketcan uses the kernel peak_usb driver and configures PEAK interfaces only:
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
    echo 'PCAN-Basic character devices:'
    find /dev -maxdepth 1 -type c -name 'pcan*' -print 2>/dev/null
    echo 'PEAK SocketCAN interfaces:'
    while IFS= read -r iface; do
        command -v ip >/dev/null && ip -details link show dev "$iface"
    done < <(peak_interfaces)
    return 0
}

require_module() {
    modinfo "$1" >/dev/null 2>&1 || {
        if [[ "$1" == pcan ]]; then
            echo "Install PEAK's Linux driver for $(uname -r) in character-device mode:" >&2
            echo '  https://www.peak-system.com/fileadmin/media/linux/index.htm' >&2
            echo '  make clean && make NET=NO && sudo make install && sudo depmod -a' >&2
            echo 'Run these build commands inside the extracted PEAK driver source.' >&2
        fi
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
        basic|pcan|socketcan) ;;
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
    if [[ "$mode" == basic || "$mode" == pcan ]]; then
        [[ ${#requested[@]} -eq 0 && "$sample_point" == 0.75 ]] || fail 'basic takes no interface/timing options.'
        require_module pcan
        # A SocketCAN build of the vendor driver cannot serve PCAN-Basic.
        if loaded pcan && [[ -n $(peak_interfaces) ]]; then
            fail 'pcan is a netdev build. Install the character driver with NET=NO first.'
        fi
        while IFS= read -r iface; do
            ip link set dev "$iface" down
        done < <(peak_interfaces)
        if loaded peak_usb; then
            modprobe -r peak_usb || fail 'peak_usb is busy; close PEAK CAN sessions and retry.'
        fi
        if ! modprobe pcan; then
            modprobe peak_usb || true
            fail 'Cannot load pcan; restored peak_usb. Check driver build/Secure Boot.'
        fi
        settle_devices
        compgen -G '/dev/pcan*' >/dev/null || fail 'No /dev/pcan* device. Check USB connection and install pcan with NET=NO.'
        echo 'PCAN-Basic mode ready. Use CanConnectionInfo::UsbCanAdapter::PCAN.'
        return
    fi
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
