"""The main window: header bar, menu, dialogs and the table."""

from gi.repository import Adw, Gio, GLib, Gtk

from freecell.deals import MAX_DEAL, random_deal_number
from freecell.session import Session
from freecell.settings import Settings
from freecell.statistics import Statistics
from freecell.storage import Store

from . import APP_ID
from .assist import Assist
from .board import Board
from .dialogs import Preferences, StatisticsDialog, clock_text

COLOR_SCHEMES = {"system": Adw.ColorScheme.DEFAULT,
                 "light": Adw.ColorScheme.FORCE_LIGHT,
                 "dark": Adw.ColorScheme.FORCE_DARK}

SHORTCUTS = [
    ("Game", [("New game", "<Control>n"), ("Choose a deal", "<Control>g"),
              ("Restart this deal", "<Control>r"), ("Undo", "<Control>z"),
              ("Redo", "<Control><Shift>z")]),
    ("Help", [("Hint", "<Control>h"), ("Show the solution", "<Control>s"),
              ("Pause or play the solution", "<Control>p")]),
    ("Table", [("Move around", "Left Right Up Down"),
               ("Select or place cards", "space Return"),
               ("Send a card to its foundation", "f"),
               ("Clear the selection", "Escape")]),
]


def moves_text(count: int) -> str:
    return f"{count} move" if count == 1 else f"{count} moves"


def deal_number_in(text: str) -> int | None:
    """The deal number typed, or None if it isn't one."""
    text = text.strip()
    if text.isdecimal() and 1 <= int(text) <= MAX_DEAL:
        return int(text)
    return None


class Window(Adw.ApplicationWindow):
    __gtype_name__ = "FreecellWindow"

    def __init__(self, store: Store, deal_number: int | None = None, **properties):
        """Carries on the saved game, unless given a deal to start."""
        self.settings = Settings.from_dict(store.load("settings"))
        super().__init__(title="FreeCell", default_width=self.settings.width,
                         default_height=self.settings.height,
                         maximized=self.settings.maximized,
                         width_request=360, height_request=360, **properties)
        self._store = store
        self.statistics = Statistics.from_dict(store.load("statistics"))
        self.set_theme(self.settings.theme)
        # A game that can be gone back to, and the statistics from before leaving it.
        self._previous: tuple[Session, Statistics] | None = None
        self._was_won = False
        self._win_to_show: str | None = None  # a heading, until the cards land
        self.board = Board(self._first_session(deal_number), self.settings.deck)
        self._saved_position = None
        self.board.connect("changed", self._on_changed)
        self.board.connect("settled", self._on_settled)
        self._add_actions()

        self.title = Adw.WindowTitle()
        header = Adw.HeaderBar(title_widget=self.title)
        header.pack_start(Gtk.Button(
            label="New Game", action_name="win.new-game", tooltip_text="Deal a new game",
            focus_on_click=False))
        header.pack_start(Gtk.Button(
            label="Hint", action_name="win.hint", tooltip_text="Show a good move",
            focus_on_click=False))
        menu = Gio.Menu()
        for section in ([("Choose Deal…", "choose-deal"), ("Restart Deal", "restart"),
                         ("Show Solution", "solution")],
                        [("Statistics", "statistics"), ("Preferences", "preferences")],
                        [("Keyboard Shortcuts", "shortcuts"), ("About FreeCell", "about")]):
            part = Gio.Menu()
            for label, action in section:
                part.append(label, f"win.{action}")
            menu.append_section(None, part)
        header.pack_end(Gtk.MenuButton(
            icon_name="open-menu-symbolic", menu_model=menu, primary=True,
            tooltip_text="Main menu"))
        for icon, action, tip in (("edit-redo-symbolic", "redo", "Redo"),
                                  ("edit-undo-symbolic", "undo", "Undo")):
            header.pack_end(Gtk.Button(
                icon_name=icon, action_name=f"win.{action}", tooltip_text=tip,
                focus_on_click=False))

        self._toasts = Adw.ToastOverlay(child=self.board)
        self.assist = Assist(self.board, self._toasts, self._refresh,
                             self.settings.speed)
        view = Adw.ToolbarView(content=self._toasts)
        view.add_top_bar(header)
        view.add_top_bar(self.assist.banner)
        view.add_bottom_bar(self.assist.bar)
        self.set_content(view)
        self.set_focus(self.board)

        self.connect("notify::is-active", self._on_active)
        self._ticker = GLib.timeout_add(500, self._on_tick)
        self.connect("close-request", self._on_close)
        self.assist.set_notices(self.settings.dead_ends)
        self._save_game()

    def _first_session(self, deal_number):
        auto_play = self.settings.auto_play
        if deal_number is None:
            try:
                session = Session.load(self._store.load("game"))
            except ValueError:  # nothing saved, or nothing usable
                pass
            else:
                if not session.is_won:
                    session.auto_play = auto_play
                    return session
        return Session(deal_number or random_deal_number(), auto_play=auto_play)

    def _add_actions(self):
        for name, action in {
            "new-game": self._new_game,
            "choose-deal": self._choose_deal,
            "restart": lambda: self._start(self.board.session.deal_number),
            "go-back": self._go_back,
            "undo": self.board.undo,
            "redo": self.board.redo,
            "hint": lambda: self.assist.hint(),
            "solution": lambda: self.assist.show_solution(),
            "play-pause": lambda: self.assist.play_pause(),
            "step": lambda: self._step(),
            "stop-solution": lambda: self.assist.stop_solution(),
            "statistics": lambda: StatisticsDialog(
                self.statistics, self._reset_statistics).present(self),
            "preferences": lambda: Preferences(self).present(self),
            "shortcuts": self._show_shortcuts,
            "about": self._show_about,
        }.items():
            entry = Gio.SimpleAction.new(name, None)
            entry.connect("activate", lambda _a, _p, run=action: run())
            self.add_action(entry)
        for name, state, change in (
                ("auto-play", self.settings.auto_play, self._set_auto_play),
                ("dead-ends", self.settings.dead_ends, self._set_dead_ends)):
            entry = Gio.SimpleAction.new_stateful(name, None, GLib.Variant("b", state))
            entry.connect("change-state", self._on_switch, change)
            self.add_action(entry)

    def _on_switch(self, action, value, change):
        action.set_state(value)
        change(value.get_boolean())

    def switch(self, name: str, on: bool):
        """Turn one of the switch actions on or off."""
        self.lookup_action(name).change_state(GLib.Variant("b", on))

    def _set_auto_play(self, on):
        self.settings.auto_play = self.board.session.auto_play = on
        self._save_settings()

    def _set_dead_ends(self, on):
        self.settings.dead_ends = on
        self.assist.set_notices(on)
        self._save_settings()

    def set_theme(self, theme: str):
        self.settings.theme = theme
        Adw.StyleManager.get_default().set_color_scheme(COLOR_SCHEMES[theme])
        self._save_settings()

    def set_deck(self, deck: str):
        self.settings.deck = deck
        self.board.show_deck(deck)
        self._save_settings()

    # --- keeping things between runs ---

    def _save_settings(self):
        self._store.save("settings", self.settings.to_dict())

    def _save_game(self):
        self._saved_position = self.board.session.position
        self._store.save("game", self.board.session.save())

    def _set_statistics(self, statistics):
        self.statistics = statistics
        self._store.save("statistics", statistics.to_dict())

    def _reset_statistics(self):
        self._forget_previous()  # going back would bring the old numbers back too
        self._set_statistics(Statistics())

    def _step(self):
        self.assist.pause()
        self.assist.step()

    # --- starting games ---

    def _new_game(self):
        self._start(random_deal_number())

    def _start(self, deal_number):
        """Switch to another game, offering a way back to one in progress."""
        old = self.board.session
        self._forget_previous()
        if old.was_played and not old.is_won:
            old.pause()
            self._previous = (old, self.statistics)
            if not (old.counted or old.assisted or deal_number == old.deal_number):
                self._set_statistics(self.statistics.with_loss())
            self._toasts.add_toast(Adw.Toast(
                title=f"Left deal {old.deal_number}", button_label="Go Back",
                action_name="win.go-back", timeout=8))
        self.board.show_session(Session(deal_number, auto_play=self.settings.auto_play))

    def _go_back(self):
        if self._previous is not None:
            session, statistics = self._previous
            self._forget_previous()
            session.resume()
            session.auto_play = self.settings.auto_play
            self._set_statistics(statistics)
            self.board.show_session(session)

    def _forget_previous(self):
        self._previous = None
        self._toasts.dismiss_all()

    def _choose_deal(self):
        dialog = Adw.AlertDialog(
            heading="Choose Deal", body=f"Enter a number from 1 to {MAX_DEAL:,}. "
            "The numbers match Microsoft FreeCell.", default_response="play", close_response="cancel")
        dialog.number = Gtk.Entry(
            text=str(self.board.session.deal_number), activates_default=True,
            input_purpose=Gtk.InputPurpose.DIGITS)
        dialog.number.update_property([Gtk.AccessibleProperty.LABEL], ["Deal number"])
        dialog.set_extra_child(dialog.number)
        dialog.add_response("cancel", "Cancel")
        dialog.add_response("play", "Play")
        dialog.set_response_appearance("play", Adw.ResponseAppearance.SUGGESTED)

        def respond(_dialog, response):
            if response == "play":
                self._start(deal_number_in(dialog.number.get_text()))
        dialog.connect("response", respond)
        dialog.number.connect("changed", lambda entry: dialog.set_response_enabled(
            "play", deal_number_in(entry.get_text()) is not None))
        dialog.set_focus(dialog.number)
        dialog.present(self)

    # --- keeping the window up to date ---

    def _on_changed(self, _board):
        session = self.board.session
        won = session.is_won
        if won and not session.counted:
            session.counted = True
            self._forget_previous()
            if not session.assisted:
                self._set_statistics(
                    self.statistics.with_win(session.elapsed, session.move_count))
        if won and not self._was_won:
            self._win_to_show = ("Solution Finished" if self.assist.is_stepping
                                 else "You Won!")
        elif not won:
            self._win_to_show = None
        self._was_won = won
        self.assist.board_changed()
        if session.position != self._saved_position:
            self._save_game()

    def _on_settled(self, _board):
        if self._win_to_show is not None:
            heading, self._win_to_show = self._win_to_show, None
            self._show_win(heading)

    def _refresh(self):
        session = self.board.session
        self.title.set_title(f"Deal {session.deal_number}")
        self.title.set_subtitle(
            "Looking for a solution…" if self.assist.is_searching else
            f"{moves_text(session.move_count)} · {clock_text(session.elapsed)}")
        self.lookup_action("undo").set_enabled(session.can_undo)
        self.lookup_action("redo").set_enabled(session.can_redo)
        for name, on in (("hint", not session.is_won), ("solution", not session.is_won),
                         ("play-pause", self.assist.can_play),
                         ("step", self.assist.can_step),
                         ("stop-solution", self.assist.can_play)):
            self.lookup_action(name).set_enabled(on)

    def _on_tick(self):
        self._refresh()
        return GLib.SOURCE_CONTINUE

    def _on_active(self, *_):
        if self.is_active():
            self.board.session.resume()
        else:
            self.board.session.pause()

    def _on_close(self, _window):
        if self._ticker:
            GLib.source_remove(self._ticker)
            self._ticker = 0
            self._save_game()  # for the time played
            self.settings.width, self.settings.height = self.get_default_size()
            self.settings.maximized = self.is_maximized()
            self.settings.speed = self.assist.speed
            self._save_settings()
            self.board.close()
        self.assist.close()
        return False

    # --- dialogs ---

    def _show_win(self, heading: str):
        session = self.board.session
        dialog = Adw.AlertDialog(
            heading=heading,
            body=f"Deal {session.deal_number} in {moves_text(session.move_count)} "
                 f"and {clock_text(session.elapsed)}.",
            default_response="new", close_response="close")
        dialog.add_response("close", "Close")
        dialog.add_response("new", "New Game")
        dialog.set_response_appearance("new", Adw.ResponseAppearance.SUGGESTED)
        dialog.connect("response", lambda _d, r: r == "new" and self._new_game())
        dialog.present(self)

    def _show_shortcuts(self):
        dialog = Adw.ShortcutsDialog()
        for title, items in SHORTCUTS:
            section = Adw.ShortcutsSection(title=title)
            for name, keys in items:
                section.add(Adw.ShortcutsItem(title=name, accelerator=keys))
            dialog.add(section)
        dialog.present(self)

    def _show_about(self):
        dialog = Adw.AboutDialog(application_name="FreeCell", version="0.1.0",
                                 comments="Play FreeCell, with hints and solutions",
                                 application_icon=APP_ID, developer_name="David McWha",
                                 copyright="© 2026 David McWha",
                                 license_type=Gtk.License.GPL_3_0)
        dialog.add_credit_section("Card pictures (public domain)", [
            "Adrian Kennard https://www.me.uk/cards/",
            "Dmitry Fomin https://commons.wikimedia.org/wiki/"
            "Category:SVG_English_pattern_playing_cards"])
        dialog.present(self)
