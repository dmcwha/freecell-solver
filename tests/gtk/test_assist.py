from conftest import pump
from gi.repository import Gtk

from freecell.deals import deal
from freecell.game import Game
from freecell.position import Move, cell, column
from freecell.solver import Status
from helpers import board as make_board
from test_window import act, enabled

STUCK = make_board("KS", foundations=(13, 13, 13, 11))  # the queen is missing


def use(window, position):
    window.board.session._game = Game(position)
    window.board._change(lambda: None)


def toast(window):
    return window.assist.last_message


def test_hint_marks_a_good_move_without_playing_it(window):
    act(window, "hint")
    assert pump(lambda: window.board.hint is not None, 20)
    assert window.board.session.position.is_legal(window.board.hint)
    assert window.board.session.position == deal(1)
    window.board.play(window.board.hint)
    assert window.board.hint is None


def test_hint_says_when_there_is_no_way_to_win(window):
    use(window, STUCK)
    act(window, "hint")
    assert pump(lambda: toast(window) is not None, 20)
    assert "can’t be won" in toast(window)
    assert window.board.hint is None


def test_moving_on_drops_a_hint_that_is_still_being_worked_out(window):
    act(window, "hint")
    window.board.play(Move(column(0), cell(0)))
    assert not window.assist.guide.is_working
    pump(timeout=0.5)
    assert window.board.hint is None


def test_solution_plays_to_the_end(window):
    window.assist.set_speed(0.001)
    act(window, "solution")
    assert pump(lambda: window.board.session.is_won, 30)
    assert pump(lambda: window.get_visible_dialog() is not None, 2)
    assert window.get_visible_dialog().get_heading() == "Solution Finished"
    assert not window.assist.bar.get_revealed()


def test_pause_and_step(window):
    window.assist.set_speed(0.05)
    act(window, "solution")
    assert window.assist.bar.get_revealed()
    assert pump(lambda: window.board.session.move_count >= 2, 20)
    act(window, "play-pause")
    count = window.board.session.move_count
    pump(timeout=0.3)
    assert window.board.session.move_count == count
    act(window, "step")
    assert window.board.session.move_count > count
    act(window, "play-pause")
    assert pump(lambda: window.board.session.move_count > count + 2, 5)


def test_player_can_take_over(window):
    window.assist.set_speed(0.05)
    act(window, "solution")
    assert pump(lambda: window.board.session.move_count >= 2, 20)
    window.board.drag_gesture.emit("drag-begin", 1, 1)
    count = window.board.session.move_count
    pump(timeout=0.3)
    assert window.board.session.move_count == count  # paused as soon as touched
    act(window, "undo")
    assert not window.assist.bar.get_revealed()  # a move of their own ends it


def test_starting_another_game_ends_the_solution(window):
    act(window, "solution")
    act(window, "new-game")
    assert not window.assist.bar.get_revealed()
    assert not window.assist.guide.is_working


def test_dead_end_notice_is_optional(window):
    use(window, STUCK)
    pump(timeout=0.3)
    assert not window.assist.guide.is_working
    assert not window.assist.banner.get_revealed()
    act(window, "dead-ends")
    assert pump(lambda: window.assist.banner.get_revealed(), 20)
    act(window, "dead-ends")
    assert not window.assist.banner.get_revealed()


def test_dead_end_notice_goes_away_on_undo(window):
    act(window, "dead-ends")
    board = window.board
    board.play(Move(column(0), cell(0)))
    window.assist.guide.stop()
    window.assist.guide._verdicts[board.session.position] = Status.UNSOLVABLE
    window.assist.refresh()
    assert window.assist.banner.get_revealed()
    act(window, "undo")
    assert not window.assist.banner.get_revealed()


def test_safe_cards_play_themselves_unless_switched_off(window):
    use(window, make_board("5S AS 9H"))
    window.board.play(Move(column(0), cell(0)))
    assert window.board.session.position.foundations[3] == 1
    act(window, "auto-play")
    use(window, make_board("5S AS 9H"))
    window.board.play(Move(column(0), cell(0)))
    assert window.board.session.position.foundations[3] == 0
    act(window, "new-game")
    assert not window.board.session.auto_play


def test_hint_is_off_once_won(window):
    use(window, make_board(foundations=(13, 13, 13, 13)))
    assert not enabled(window, "hint") and not enabled(window, "solution")


def test_closing_stops_the_solver(window):
    act(window, "hint")
    solver = window.assist.guide._solver
    window.close()
    pump()
    assert not solver.is_running


def test_an_impossible_deal_is_not_blamed_on_the_player(window):
    window._start(781948)
    act(window, "solution")
    assert pump(lambda: toast(window) is not None, 20)
    assert toast(window) == "This deal can’t be won"


def test_solution_waits_for_cards_to_land(window):
    Gtk.Settings.get_default().props.gtk_enable_animations = True
    window.assist.set_speed(0.001)
    gliding, step = [], window.assist.step

    def watched():
        gliding.append(window.board.is_gliding)
        step()
    window.assist.step = watched
    act(window, "solution")
    assert pump(lambda: len(gliding) >= 5, 20)
    assert not any(gliding)
