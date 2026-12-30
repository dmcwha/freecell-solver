"""Hints, playing out a solution, and the dead-end notice."""

import time

from gi.repository import Adw, GLib, Gtk

from freecell.guide import Guide
from freecell.solver import Status

from .board import Board

POLL_MS = 40
SPEEDS = [("Slow", 1.2), ("Normal", 0.6), ("Fast", 0.25)]
SEARCH_SHOWN_AFTER = 0.4  # seconds, so that quick answers don't flash a message

DEAD_END = "You can’t win from here"
NO_WIN = "This position can’t be won. Undo and try another way."
NO_WIN_AT_ALL = "This deal can’t be won"
NO_ANSWER = "Couldn’t find a solution from here"


class Assist:
    def __init__(self, board: Board, toasts: Adw.ToastOverlay, on_update, speed: int):
        self.guide = Guide()
        self.last_message: str | None = None
        self.is_stepping = False  # true while the solution itself moves cards
        self._board = board
        self._toasts = toasts
        self._on_update = on_update
        self._timer = 0
        self._seen = board.session.position
        self._hint_wanted = False
        self._showing = False  # the solution bar is up
        self._playing = False  # and the solution isn't paused
        self._stepped_at = 0.0
        self._asked_at = 0.0
        self._notices = False

        self.banner = Adw.Banner(title=DEAD_END, button_label="Undo",
                                 action_name="win.undo")
        self._play_button = Gtk.Button(action_name="win.play-pause", focus_on_click=False)
        step = Gtk.Button(icon_name="media-skip-forward-symbolic", tooltip_text="Next Move",
                          action_name="win.step", focus_on_click=False)
        self._speeds = Gtk.DropDown.new_from_strings([name for name, _ in SPEEDS])
        self._speeds.set_tooltip_text("Speed")
        self._speeds.connect("notify::selected", lambda *_: self.set_speed(
            SPEEDS[self.speed][1]))
        self.choose_speed(speed)
        self.set_speed(SPEEDS[speed][1])
        self.bar = Gtk.ActionBar(revealed=False)
        for widget in (self._play_button, step, self._speeds):
            self.bar.pack_start(widget)
        self.bar.pack_end(Gtk.Button(label="Take Over", action_name="win.stop-solution",
                                     tooltip_text="Stop the solution and play on yourself",
                                     focus_on_click=False))
        board.connect("touched", lambda _board: self.pause())

    # --- what the player asks for ---

    def hint(self):
        self._hint_wanted = True
        self._ask()

    def show_solution(self):
        self._showing = self._playing = True
        self._stepped_at = 0.0
        self._ask()

    def play_pause(self):
        if self._playing:
            self.pause()
        elif self._showing:
            self._playing = True
            self._stepped_at = 0.0
            self._ask()

    def pause(self):
        self._playing = False
        self.refresh()

    def step(self):
        """Play the next move of the solution, if it is known."""
        move = self.guide.next_move(self._board.session.position)
        if move is None:
            return
        self._stepped_at = time.monotonic()
        self.is_stepping = True
        self._board.session.assisted = True
        try:
            self._board.play(move)
        finally:
            self.is_stepping = False

    def stop_solution(self):
        self._showing = self._playing = False
        self.refresh()

    @property
    def speed(self) -> int:
        """Which of SPEEDS is chosen."""
        return self._speeds.get_selected()

    def choose_speed(self, which: int):
        self._speeds.set_selected(which)

    def set_speed(self, seconds: float):
        self._step_seconds = seconds

    def set_notices(self, on: bool):
        self._notices = on
        if on:
            self._check_for_dead_end()
        self.refresh()

    # --- following the game ---

    @property
    def is_searching(self) -> bool:
        """Whether the player has been waiting a moment for an answer."""
        return ((self._hint_wanted or self._showing) and self.guide.is_working
                and time.monotonic() - self._asked_at > SEARCH_SHOWN_AFTER)

    @property
    def can_play(self) -> bool:
        return self._showing

    @property
    def can_step(self) -> bool:
        position = self._board.session.position
        return self._showing and self.guide.next_move(position) is not None

    def board_changed(self):
        position = self._board.session.position
        if position != self._seen:
            self._seen = position
            self._hint_wanted = False
            if not self.is_stepping or position.is_won():
                self._showing = self._playing = False
            if self._showing:
                self.guide.look_into(position)  # known already, except in odd cases
            else:
                self.guide.stop()
            self._check_for_dead_end()
        self.refresh()

    def refresh(self):
        position = self._board.session.position
        self.bar.set_revealed(self._showing)
        self._play_button.set_icon_name(
            "media-playback-pause-symbolic" if self._playing
            else "media-playback-start-symbolic")
        self._play_button.set_tooltip_text("Pause" if self._playing else "Play")
        dead_end = self._notices and self.guide.verdict(position) is Status.UNSOLVABLE
        if dead_end and not self.banner.get_revealed():
            self._board.say(DEAD_END)
        self.banner.set_revealed(dead_end)
        self._on_update()

    def close(self):
        self.guide.stop()
        if self._timer:
            GLib.source_remove(self._timer)
            self._timer = 0

    # --- waiting for the solver and pacing the solution ---

    def _ask(self):
        self._asked_at = time.monotonic()
        self.guide.look_into(self._board.session.position)
        self._keep_ticking()
        self.refresh()

    def _check_for_dead_end(self):
        if self._notices and not self._board.session.is_won:
            self.guide.look_into(self._board.session.position)
            self._keep_ticking()

    def _keep_ticking(self):
        if not self._timer:
            self._timer = GLib.timeout_add(POLL_MS, self._tick)

    def _tick(self):
        self.guide.update()
        position = self._board.session.position
        verdict = self.guide.verdict(position)
        if verdict is Status.SOLVED:
            if self._hint_wanted:
                self._board.show_hint(self.guide.next_move(position))
            elif (self._playing and not self._board.is_gliding
                  and time.monotonic() - self._stepped_at >= self._step_seconds):
                self.step()
        elif verdict is not None and (self._hint_wanted or self._showing):
            if verdict is Status.GAVE_UP:
                self._say(NO_ANSWER)
            else:
                self._say(NO_WIN if self._board.session.can_undo else NO_WIN_AT_ALL)
            self._showing = self._playing = False
        if verdict is not None:
            self._hint_wanted = False
        self.refresh()
        if self.guide.is_working or self._playing:
            return GLib.SOURCE_CONTINUE
        self._timer = 0
        return GLib.SOURCE_REMOVE

    def _say(self, message):
        self.last_message = message
        self._toasts.add_toast(Adw.Toast(title=message, timeout=4))
