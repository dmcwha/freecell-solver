"""The GNOME app. Everything that needs GTK is in this package."""

import gi

gi.require_version("Gtk", "4.0")
gi.require_version("Adw", "1")
gi.require_version("Gsk", "4.0")

# Also the name of the icon and app list entry. See data/ and install.sh.
APP_ID = "io.github.dmcwha.FreeCell"
