#!/bin/sh
# Installs FreeCell for the current user, or updates or removes it.
set -eu

APP_ID=io.github.dmcwha.FreeCell
PYTHON=${FREECELL_PYTHON:-/usr/bin/python3}
MARK="# Written by the FreeCell install.sh"

source=$(cd "$(dirname "$0")" && pwd)
share=${XDG_DATA_HOME:-$HOME/.local/share}
program=$HOME/.local/lib/freecell-solver
launcher=$HOME/.local/bin/freecell
entry=$share/applications/$APP_ID.desktop
icon=$share/icons/hicolor/scalable/apps/$APP_ID.svg
saves=$share/freecell-solver

fail() {
    echo "$1" >&2
    exit "${2:-1}"
}

launcher_is_ours() {
    grep -qxF "$MARK" "$launcher" 2>/dev/null
}

uninstall() {
    rm -rf "$program"
    rm -f "$entry" "$icon"
    if launcher_is_ours; then
        rm -f "$launcher"
    fi
    echo "FreeCell has been removed."
    if [ -d "$saves" ]; then
        echo "Your saved game, statistics and preferences are still in $saves"
    fi
}

check_packages() {
    "$PYTHON" - <<'EOF' || fail "FreeCell can't run with what is installed here. On Fedora, try:
    sudo dnf install python3-gobject gtk4 libadwaita librsvg2
Then run this again from a normal terminal, not one inside a Flatpak app."
import sys
try:
    import gi
    gi.require_version("Gtk", "4.0")
    gi.require_version("Adw", "1")
    from gi.repository import Adw, Gtk
except (ImportError, ValueError) as error:
    sys.exit(f"Missing: {error}")
if sys.version_info < (3, 12):
    sys.exit("Python 3.12 or newer is needed.")
if (Adw.MAJOR_VERSION, Adw.MINOR_VERSION) < (1, 8):
    sys.exit("libadwaita 1.8 or newer is needed.")
try:
    import cairo
    gi.require_version("Rsvg", "2.0")
except (ImportError, ValueError):
    print("Note: only the basic cards will work until librsvg2 is installed.")
EOF
}

install_all() {
    check_packages
    if [ -e "$launcher" ] && ! launcher_is_ours; then
        fail "$launcher already exists and isn't FreeCell's. Move it first."
    fi

    # Prepare a complete new copy before replacing the old one.
    fresh=$program.new
    rm -rf "$fresh"
    trap 'rm -rf "$fresh"' EXIT
    mkdir -p "$fresh" "$(dirname "$launcher")" "$(dirname "$entry")" "$(dirname "$icon")"
    cp -R "$source/src/freecell" "$source/src/freecell_gtk" "$source/LICENSE" "$fresh/"
    find "$fresh" -name __pycache__ -type d -prune -exec rm -rf {} +
    rm -rf "$program"
    mv "$fresh" "$program"

    # -P keeps files in the current folder from being mistaken for Python's own.
    cat > "$launcher" <<EOF
#!/bin/sh
$MARK
PYTHONPATH=$(quote "$program") exec $(quote "$PYTHON") -P -m freecell_gtk "\$@"
EOF
    chmod 755 "$launcher"
    cp "$source/data/$APP_ID.svg" "$icon"
    cp "$source/data/$APP_ID.desktop" "$entry"
    printf 'Exec="%s"\n' "$launcher" >> "$entry"
    touch "$share/icons/hicolor"  # so that the new icon is noticed

    echo "FreeCell is installed. Look for it in your app list."
    echo "To update it, run this again. To remove it, run: $0 --uninstall"
}

quote() {
    printf "'%s'" "$(printf '%s' "$1" | sed "s/'/'\\\\''/g")"
}

if [ "$(id -u)" = 0 ]; then
    fail "Run this as yourself, without sudo. It installs into your home folder."
fi
case "$#:${1-}" in
    0:) install_all ;;
    1:--uninstall) uninstall ;;
    *) fail "Usage: $0 [--uninstall]" 2 ;;
esac
