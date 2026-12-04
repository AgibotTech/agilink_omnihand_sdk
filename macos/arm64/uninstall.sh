#!/bin/bash
set -euo pipefail
PREFIX="${HOME}/.local/opt/omnihand"
PYTHON=""
while (($#)); do
    case "$1" in
        --prefix|--python)
            (($# >= 2)) || { echo "Missing value for $1" >&2; exit 2; }
            if [[ "$1" == --prefix ]]; then PREFIX="$2"; else PYTHON="$2"; fi
            shift 2 ;;
        -h|--help)
            echo 'Usage: bash uninstall.sh [--prefix PATH] [--python PATH]'
            echo 'Remove the managed SDK directory; optionally uninstall omnihand from the selected Python.'
            exit 0 ;;
        *) echo "Unknown option: $1" >&2; exit 2 ;;
    esac
done
[[ "$(uname -s)" == Darwin ]] || { echo 'Run on macOS' >&2; exit 1; }
[[ "$PREFIX" == /* && "$PREFIX" != / && ! -L "$PREFIX" ]] || {
    echo 'Use an absolute managed SDK prefix' >&2; exit 2;
}
[[ -d "$PREFIX" && -f "$PREFIX/.omnihand-install" ]] || {
    echo 'SDK marker missing; refusing to remove an unmanaged directory' >&2; exit 1;
}
PREFIX="$(cd "$PREFIX" && pwd -P)"
[[ "$(cat "$PREFIX/.omnihand-install")" == "$PREFIX" && "$PREFIX" != / ]] || {
    echo 'SDK marker does not match the installation path' >&2; exit 1;
}
if [[ -n "$PYTHON" ]]; then "$PYTHON" -m pip uninstall --yes omnihand; fi
rm -rf -- "$PREFIX"
echo "Removed SDK: $PREFIX"
