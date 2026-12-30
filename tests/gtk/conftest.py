"""These tests need GTK 4, libadwaita and a display. See tests/conftest.py."""

import time

import gi
import pytest

gi.require_version("Gtk", "4.0")
gi.require_version("Adw", "1")
from gi.repository import Adw, GLib, Gtk  # noqa: E402

Adw.init()


def pump(until=lambda: False, timeout=0.05):
    """Run the main loop until a condition holds or time runs out."""
    context, end = GLib.MainContext.default(), time.monotonic() + timeout
    while not until() and time.monotonic() < end:
        if not context.iteration(False):
            time.sleep(0.002)
    return until()


@pytest.fixture
def open_window(tmp_path):
    """Opens windows that keep their files in a temporary folder."""
    from freecell.storage import Store
    from freecell_gtk.window import Window

    Gtk.Settings.get_default().props.gtk_enable_animations = False
    opened = []

    def open_one(deal_number=None):
        w = Window(store=Store(tmp_path), deal_number=deal_number)
        opened.append(w)
        w.present()
        assert pump(lambda: w.board.get_width() > 0, 5)
        return w

    yield open_one
    for w in opened:
        w.close()
    pump()
    Adw.StyleManager.get_default().set_color_scheme(Adw.ColorScheme.DEFAULT)


@pytest.fixture
def window(open_window):
    return open_window(deal_number=1)
