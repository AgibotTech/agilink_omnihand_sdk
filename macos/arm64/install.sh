#!/bin/bash
# Distributed as install.sh beside cpp/ and python/ in the release package.
set -euo pipefail
PACKAGE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PREFIX="${HOME}/.local/opt/omnihand"
PYTHON=""
while (($#)); do
    case "$1" in
        --prefix|--python)
            (($# >= 2)) || { echo "Missing value for $1" >&2; exit 2; }
            if [[ "$1" == --prefix ]]; then PREFIX="$2"; else PYTHON="$2"; fi
            shift 2 ;;
        -h|--help)
            echo 'Usage: bash install.sh [--prefix PATH] [--python PATH]'
            echo 'Install C++ SDK to ~/.local/opt/omnihand; optionally install a wheel into the selected Python.'
            exit 0 ;;
        *) echo "Unknown option: $1" >&2; exit 2 ;;
    esac
done
[[ "$(uname -s)" == Darwin ]] || { echo 'Run on macOS' >&2; exit 1; }
[[ "$PREFIX" == /* && "$PREFIX" != / ]] || { echo 'Use an absolute dedicated SDK prefix' >&2; exit 2; }
[[ -d "$PACKAGE_DIR/cpp/lib" && -d "$PACKAGE_DIR/cpp/include" ]] || {
    echo 'Run install.sh from the generated release package containing cpp/' >&2; exit 1;
}
if [[ -e "$PREFIX" ]]; then
    [[ -d "$PREFIX" && ! -L "$PREFIX" && -f "$PREFIX/.omnihand-install" ]] || {
        echo 'Existing prefix is not managed by this installer; choose another directory' >&2; exit 1;
    }
fi
mkdir -p "$PREFIX"
PREFIX="$(cd "$PREFIX" && pwd -P)"
[[ "$PREFIX" != "$PACKAGE_DIR" && "$PREFIX" != "$PACKAGE_DIR/cpp" ]] || {
    echo 'Installation prefix must differ from the release package' >&2; exit 2;
}
cp -R "$PACKAGE_DIR/cpp/." "$PREFIX/"
printf '%s\n' "$PREFIX" > "$PREFIX/.omnihand-install"
cp "$PACKAGE_DIR/uninstall.sh" "$PREFIX/uninstall.sh"
if [[ -n "$PYTHON" ]]; then
    # pip selects the matching interpreter ABI and architecture from local wheels.
    "$PYTHON" -m pip install --no-index --find-links "$PACKAGE_DIR/python" omnihand
fi
echo "C++ SDK installed: $PREFIX"
echo "CMake module path: $PREFIX/share/cmake/omnihand"
echo "Uninstall: bash \"$PREFIX/uninstall.sh\" --prefix \"$PREFIX\""
