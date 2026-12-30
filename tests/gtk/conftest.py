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
def window():
    from freecell_gtk.window import Window

    Gtk.Settings.get_default().props.gtk_enable_animations = False
    w = Window(deal_number=1)
    w.present()
    assert pump(lambda: w.board.get_width() > 0, 5)
    yield w
    w.close()
    pump()
