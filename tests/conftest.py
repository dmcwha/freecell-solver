"""Leaves out the window tests, and says so, where they can't run."""


def _missing():
    try:
        import gi
        gi.require_version("Gtk", "4.0")
        gi.require_version("Adw", "1")
        from gi.repository import Gtk
    except (ImportError, ValueError) as error:
        return str(error)
    return "" if Gtk.init_check() else "no display"


MISSING = _missing()
collect_ignore = ["gtk"] if MISSING else []


def pytest_terminal_summary(terminalreporter):
    if MISSING:
        terminalreporter.write_line(f"NOTE: window tests left out ({MISSING})")
