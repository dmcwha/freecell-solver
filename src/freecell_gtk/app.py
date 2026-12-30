"""Starts the app."""

import sys
from pathlib import Path

from gi.repository import Adw, GLib

from freecell.storage import Store

from .window import Window

# To be settled before publishing: see phase 5 in PLAN.md.
APP_ID = "io.github.dmcwha.FreeCell"

ACCELERATORS = {
    "win.new-game": ["<Control>n"],
    "win.choose-deal": ["<Control>g"],
    "win.restart": ["<Control>r"],
    "win.undo": ["<Control>z"],
    "win.redo": ["<Control><Shift>z", "<Control>y"],
    "win.hint": ["<Control>h"],
    "win.solution": ["<Control>s"],
    "win.play-pause": ["<Control>p"],
    "win.preferences": ["<Control>comma"],
    "win.shortcuts": ["<Control>question"],
    "window.close": ["<Control>w", "<Control>q"],
}


class App(Adw.Application):
    def __init__(self):
        super().__init__(application_id=APP_ID)
        for action, keys in ACCELERATORS.items():
            self.set_accels_for_action(action, keys)

    def do_activate(self):
        window = self.get_active_window()
        if window is None:
            folder = Path(GLib.get_user_data_dir()) / "freecell-solver"
            window = Window(store=Store(folder), application=self)
        window.present()


def main() -> int:
    return App().run(sys.argv)
