"""The main window: header bar, menu, dialogs and the table."""

from gi.repository import Adw, Gio, GLib, Gtk

from freecell.deals import MAX_DEAL, random_deal_number
from freecell.session import Session

from .board import Board

SHORTCUTS = [
    ("Game", [("New game", "<Control>n"), ("Choose a deal", "<Control>g"),
              ("Restart this deal", "<Control>r"), ("Undo", "<Control>z"),
              ("Redo", "<Control><Shift>z")]),
    ("Table", [("Move around", "Left Right Up Down"),
               ("Select or place cards", "space Return"),
               ("Send a card to its foundation", "f"),
               ("Clear the selection", "Escape")]),
]


def clock_text(seconds: float) -> str:
    minutes, seconds = divmod(int(seconds), 60)
    hours, minutes = divmod(minutes, 60)
    return f"{hours}:{minutes:02}:{seconds:02}" if hours else f"{minutes}:{seconds:02}"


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

    def __init__(self, deal_number: int | None = None, **properties):
        super().__init__(title="FreeCell", default_width=900, default_height=700,
                         width_request=360, height_request=360, **properties)
        self._previous: Session | None = None
        self._was_won = False
        self.board = Board(Session(deal_number or random_deal_number()))
        self.board.connect("changed", self._on_changed)
        self._add_actions()

        self.title = Adw.WindowTitle()
        header = Adw.HeaderBar(title_widget=self.title)
        header.pack_start(Gtk.Button(
            label="New Game", action_name="win.new-game", tooltip_text="Deal a new game",
            focus_on_click=False))
        menu = Gio.Menu()
        for section in ([("Choose Deal…", "choose-deal"), ("Restart Deal", "restart")],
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
        view = Adw.ToolbarView(content=self._toasts)
        view.add_top_bar(header)
        self.set_content(view)
        self.set_focus(self.board)

        self.connect("notify::is-active", self._on_active)
        self._ticker = GLib.timeout_add(500, self._on_tick)
        self.connect("close-request", self._on_close)
        self._refresh()

    def _add_actions(self):
        for name, action in {
            "new-game": self._new_game,
            "choose-deal": self._choose_deal,
            "restart": lambda: self._start(Session(self.board.session.deal_number)),
            "go-back": self._go_back,
            "undo": self.board.undo,
            "redo": self.board.redo,
            "shortcuts": self._show_shortcuts,
            "about": self._show_about,
        }.items():
            entry = Gio.SimpleAction.new(name, None)
            entry.connect("activate", lambda _a, _p, run=action: run())
            self.add_action(entry)

    # --- starting games ---

    def _new_game(self):
        self._start(Session(random_deal_number()))

    def _start(self, session):
        """Switch to another game, offering a way back to one in progress."""
        old = self.board.session
        self._previous = None
        self._toasts.dismiss_all()
        if old.move_count and not old.is_won:
            old.pause()
            self._previous = old
            self._toasts.add_toast(Adw.Toast(
                title=f"Left deal {old.deal_number}", button_label="Go Back",
                action_name="win.go-back", timeout=8))
        self.board.show_session(session)

    def _go_back(self):
        if self._previous is not None:
            session, self._previous = self._previous, None
            session.resume()
            self.board.show_session(session)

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
                self._start(Session(deal_number_in(dialog.number.get_text())))
        dialog.connect("response", respond)
        dialog.number.connect("changed", lambda entry: dialog.set_response_enabled(
            "play", deal_number_in(entry.get_text()) is not None))
        dialog.set_focus(dialog.number)
        dialog.present(self)

    # --- keeping the window up to date ---

    def _on_changed(self, _board):
        won = self.board.session.is_won
        if won and not self._was_won:
            self._show_win()
        self._was_won = won
        self._refresh()

    def _refresh(self):
        session = self.board.session
        self.title.set_title(f"Deal {session.deal_number}")
        self.title.set_subtitle(
            f"{moves_text(session.move_count)} · {clock_text(session.elapsed)}")
        self.lookup_action("undo").set_enabled(session.can_undo)
        self.lookup_action("redo").set_enabled(session.can_redo)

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
        return False

    # --- dialogs ---

    def _show_win(self):
        session = self.board.session
        dialog = Adw.AlertDialog(
            heading="You Won!",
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
        Adw.AboutDialog(application_name="FreeCell", version="0.1.0",
                        comments="Play FreeCell").present(self)
