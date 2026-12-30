"""Saved games, settings and statistics."""

import json

import pytest
from conftest import pump
from gi.repository import Adw

from freecell.game import Game
from freecell.position import column
from freecell.settings import Settings
from freecell.statistics import Statistics
from helpers import board as make_board
from test_window import act

NEARLY_WON = make_board("KS", foundations=(13, 13, 13, 12))


def move(window):
    window.board.play(window.board.session.position.legal_moves()[0])


def win(window):
    window.board.session._game = Game(NEARLY_WON)
    window.board.send_home(column(0))


def test_a_game_carries_on_after_reopening(open_window):
    first = open_window(deal_number=617)
    move(first)
    move(first)
    act(first, "undo")
    expected = first.board.session.position
    first.close()
    second = open_window()
    session = second.board.session
    assert (session.deal_number, session.position) == (617, expected)
    assert session.can_undo and session.can_redo


def test_a_game_is_saved_as_it_is_played(open_window, tmp_path):
    move(open_window(deal_number=617))  # and then, say, the power fails
    assert len(json.loads((tmp_path / "game.json").read_text())["moves"]) == 1


def test_a_won_game_is_not_reopened(open_window):
    first = open_window(deal_number=1)
    win(first)
    first.close()
    assert not open_window().board.session.is_won


def test_a_nonsense_save_starts_a_new_game(open_window, tmp_path):
    (tmp_path / "game.json").write_text('{"deal": -1}')
    assert not open_window().board.session.was_played


def test_settings_are_remembered(open_window):
    first = open_window(deal_number=1)
    act(first, "auto-play")
    act(first, "dead-ends")
    first.set_theme("dark")
    first.assist.choose_speed(2)
    first.close()
    second = open_window()
    assert second.settings == Settings(auto_play=False, dead_ends=True, theme="dark",
                                       speed=2, width=second.settings.width,
                                       height=second.settings.height)
    assert not second.board.session.auto_play
    assert second.assist.speed == 2
    assert Adw.StyleManager.get_default().get_dark()


def test_preferences_window(window):
    act(window, "preferences")
    dialog = window.get_visible_dialog()
    assert dialog.auto_play.get_active() and not dialog.dead_ends.get_active()
    dialog.auto_play.set_active(False)
    dialog.dead_ends.set_active(True)
    dialog.theme.set_selected(2)
    assert not window.board.session.auto_play
    assert window.settings.dead_ends and window.settings.theme == "dark"
    assert not window.settings.auto_play


def test_the_table_draws_in_dark_mode(window):
    from gi.repository import Gtk
    light = window.board._art
    window.set_theme("dark")
    assert window.board._art is not light
    window.board.do_snapshot(Gtk.Snapshot())


# --- statistics ---

def test_a_win_counts_once(window):
    win(window)
    assert (window.statistics.played, window.statistics.won) == (1, 1)
    act(window, "undo")
    act(window, "redo")
    act(window, "new-game")
    assert (window.statistics.played, window.statistics.won) == (1, 1)


def test_leaving_a_game_is_a_loss_unless_taken_back(window):
    move(window)
    act(window, "new-game")
    assert window.statistics == Statistics().with_loss()
    act(window, "go-back")
    assert window.statistics == Statistics()


def test_going_back_is_no_longer_offered_after_a_win(window):
    move(window)
    act(window, "new-game")
    win(window)
    act(window, "go-back")
    assert (window.statistics.played, window.statistics.won) == (2, 1)
    assert window.board.session.is_won


@pytest.mark.parametrize("leave", ["new-game", "restart"])
def test_leaving_an_untouched_deal_is_not_a_loss(window, leave):
    act(window, leave)
    assert window.statistics == Statistics()


def test_restarting_the_same_deal_is_not_a_loss(window):
    move(window)
    act(window, "restart")
    assert window.statistics == Statistics()


def test_games_played_by_the_solution_do_not_count(window):
    window.assist.set_speed(0.001)
    act(window, "solution")
    assert pump(lambda: window.board.session.is_won, 30)
    assert window.statistics == Statistics()


def test_leaving_a_game_the_solution_helped_with_does_not_count(window):
    window.assist.set_speed(0.001)
    act(window, "solution")
    assert pump(lambda: window.board.session.move_count > 1, 20)
    act(window, "stop-solution")
    act(window, "new-game")
    assert window.statistics == Statistics()


def test_statistics_are_kept_shown_and_reset(open_window):
    first = open_window(deal_number=1)
    win(first)
    first.close()
    second = open_window()
    assert second.statistics.won == 1
    act(second, "statistics")
    dialog = second.get_visible_dialog()
    assert dialog.values["Win Rate"] == "100%"
    dialog.reset.emit("activated")
    pump()
    second.get_visible_dialog().emit("response", "cancel")
    assert second.statistics.won == 1
    dialog.reset.emit("activated")
    pump()
    second.get_visible_dialog().emit("response", "reset")
    assert second.statistics == Statistics()
    second.close()
    assert open_window().statistics == Statistics()
