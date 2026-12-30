from conftest import pump
from gi.repository import Gtk

from freecell.deals import deal
from freecell.game import Game
from freecell.position import Move, cell, column
from freecell.solver import solve
from helpers import board as make_board


def act(window, name):
    window.activate_action(f"win.{name}", None)


def enabled(window, name):
    return window.lookup_action(name).get_enabled()


def move(window):
    window.board.play(Move(column(0), cell(0)))


def test_title_shows_deal_moves_and_time(window):
    assert window.title.get_title() == "Deal 1"
    assert window.title.get_subtitle() == "0 moves · 0:00"
    move(window)
    assert window.title.get_subtitle().startswith("1 move · ")


def test_undo_and_redo_buttons_follow_the_game(window):
    assert not enabled(window, "undo") and not enabled(window, "redo")
    move(window)
    assert enabled(window, "undo")
    act(window, "undo")
    assert window.board.session.position == deal(1)
    assert not enabled(window, "undo") and enabled(window, "redo")
    act(window, "redo")
    assert window.board.session.move_count == 1


def test_restart(window):
    move(window)
    act(window, "restart")
    assert window.board.session.position == deal(1)
    assert window.board.session.deal_number == 1


def test_new_game_can_be_taken_back(window):
    move(window)
    old = window.board.session
    act(window, "new-game")
    assert window.board.session is not old
    act(window, "go-back")
    assert window.board.session is old
    assert old.move_count == 1


def test_choosing_a_deal(window):
    act(window, "choose-deal")
    dialog = window.get_visible_dialog()
    dialog.number.set_text("617")
    dialog.emit("response", "play")
    assert window.board.session.deal_number == 617


def test_cancelling_the_deal_chooser(window):
    act(window, "choose-deal")
    window.get_visible_dialog().emit("response", "cancel")
    assert window.board.session.deal_number == 1


def test_winning_shows_a_message(window):
    window.board.session._game = Game(make_board("KS", foundations=(13, 13, 13, 12)))
    window.board.send_home(column(0))
    assert pump(lambda: window.get_visible_dialog() is not None, 2)
    dialog = window.get_visible_dialog()
    assert "Deal 1" in dialog.get_body()
    dialog.emit("response", "new")
    assert not window.board.session.is_won


def test_shortcuts_and_about_open(window):
    for name in ("shortcuts", "about"):
        act(window, name)
        assert pump(lambda: window.get_visible_dialog() is not None, 2), name
        window.get_visible_dialog().force_close()
        assert pump(lambda: window.get_visible_dialog() is None, 2)


def test_deal_number_can_be_typed_straight_away(window):
    act(window, "choose-deal")
    number = window.get_visible_dialog().number
    assert pump(lambda: window.get_focus() is not None
                and window.get_focus().is_ancestor(number), 1)


def test_header_buttons_leave_the_keyboard_with_the_table(window):
    def buttons(widget):
        child = widget.get_first_child()
        while child is not None:
            if isinstance(child, Gtk.Button) and child.get_action_name():
                yield child
            yield from buttons(child)
            child = child.get_next_sibling()

    found = [b for b in buttons(window) if b.get_action_name().startswith("win.")]
    assert len(found) >= 3
    assert not any(b.get_focus_on_click() for b in found)


def test_enter_in_the_deal_number_box_plays_it(window):
    act(window, "choose-deal")
    number = window.get_visible_dialog().number
    assert pump(lambda: window.get_focus() is not None, 1)
    number.set_text("42")
    window.get_focus().emit("activate")
    assert pump(lambda: window.board.session.deal_number == 42, 1)
    assert pump(lambda: window.get_visible_dialog() is None, 2)


def test_only_real_deal_numbers_can_be_played(window):
    act(window, "choose-deal")
    dialog = window.get_visible_dialog()
    for text, allowed in [("", False), ("0", False), ("1000001", False), ("abc", False),
                          ("²", False), ("1000000", True), (" 5 ", True)]:
        dialog.number.set_text(text)
        assert dialog.get_response_enabled("play") is allowed, text


def test_playing_a_whole_game(window):
    act(window, "auto-play")  # off, as the solution lists every move
    for move in solve(deal(1)).moves:
        assert window.get_visible_dialog() is None
        window.board.play(move)
    assert window.board.session.is_won
    assert pump(lambda: window.get_visible_dialog() is not None, 2)


def test_win_message_waits_for_the_last_card(window):
    window.board.session._game = Game(
        make_board("KS QS JS", foundations=(13, 13, 13, 10)))
    Gtk.Settings.get_default().props.gtk_enable_animations = True
    window.board.send_home(column(0))
    assert window.board.session.is_won and window.board.is_gliding
    pump(timeout=0.2)
    assert window.get_visible_dialog() is None
    assert pump(lambda: window.get_visible_dialog() is not None, 3)
    assert not window.board.is_gliding


def test_undoing_a_win_before_the_message_cancels_it(window):
    window.board.session._game = Game(
        make_board("KS QS JS", foundations=(13, 13, 13, 10)))
    Gtk.Settings.get_default().props.gtk_enable_animations = True
    window.board.send_home(column(0))
    act(window, "undo")
    assert pump(lambda: not window.board.is_gliding, 3)
    pump(timeout=0.1)
    assert window.get_visible_dialog() is None


def test_about_names_the_licence_and_icon(window):
    act(window, "about")
    dialog = window.get_visible_dialog()
    assert dialog.get_license_type() == Gtk.License.GPL_3_0
    assert dialog.get_application_icon() == "io.github.dmcwha.FreeCell"
