import pytest
from helpers import board

from freecell.cards import CLUBS, HEARTS, SPADES
from freecell.deals import IMPOSSIBLE_DEALS, MAX_DEAL, deal, random_deal_number
from freecell.game import Game
from freecell.position import Move, cell, column, foundation
from freecell.session import Selection, Session


class Clock:
    now = 100.0

    def __call__(self):
        return self.now


def session(position, clock=None):
    s = Session(1, clock=clock or Clock())
    s._game = Game(position)
    return s


# --- clicking ---

def test_starts_with_the_numbered_deal():
    s = Session(617)
    assert (s.deal_number, s.position, s.selection) == (617, deal(617), None)


def test_click_card_then_target_moves_it():
    s = session(board("9C 5H", "6S"))
    assert not s.click(column(0))
    assert s.selection == Selection(column(0), 1)
    assert s.click(column(1))
    assert s.position == board("9C", "6S 5H")
    assert s.selection is None


def test_clicking_up_a_run_selects_all_of_it():
    s = session(board("KC 7H 6S", "8C"))
    s.click(column(0), 2)
    assert s.click(column(1))
    assert s.position == board("KC", "8C 7H 6S")


def test_clicking_a_card_that_cannot_be_picked_up_selects_nothing():
    s = session(board("KC 7H 6S"))
    s.click(column(0), 3)
    assert s.selection is None


def test_clicking_empty_places_selects_nothing():
    s = session(board("KC"))
    for place in (column(1), cell(0), foundation(CLUBS)):
        s.click(place)
        assert s.selection is None


def test_clicking_the_selection_again_clears_it():
    s = session(board("KC"))
    s.click(column(0))
    s.click(column(0))
    assert s.selection is None


def test_clicking_an_impossible_target_selects_that_instead():
    s = session(board("5H", "9C"))
    s.click(column(0))
    assert not s.click(column(1))
    assert s.selection == Selection(column(1), 1)


def test_impossible_empty_target_clears_the_selection():
    s = session(board("5H"))
    s.click(column(0))
    assert not s.click(foundation(HEARTS))
    assert s.selection is None


# --- sending cards home ---

def test_send_home():
    s = session(board("5H AS"))
    assert s.send_home(column(0))
    assert s.position == board("5H", foundations=(0, 0, 0, 1))
    assert not s.send_home(column(0))


def test_send_home_from_a_free_cell_and_clears_selection():
    s = session(board("KC", cells="AS"))
    s.click(cell(0))
    assert s.send_home(cell(0))
    assert s.selection is None


def test_send_home_from_an_empty_place():
    assert not session(board("KC")).send_home(cell(0))


# --- targets, undo and winning ---

def test_targets_for_dragging():
    s = session(board("5H", "6S", "9C", "KC", "KD", "KH", "KS", "QS", cells="AC AD AH"))
    assert set(s.targets(column(0), 1)) == {column(1), cell(3)}
    assert s.targets(column(0), 2) == []


def test_undo_redo_and_restart_clear_the_selection():
    s = session(deal(1))
    s.play(Move(column(0), cell(0)))
    for action in (s.undo, s.redo, s.restart):
        s.click(column(1))
        action()
        assert s.selection is None
    assert s.position == deal(1) and s.move_count == 0 and not s.can_undo


def test_undo_with_nothing_to_undo_is_harmless():
    s = Session(1)
    s.undo()
    s.redo()
    assert s.position == deal(1)


def test_winning():
    s = session(board("KS", foundations=(13, 13, 13, 12)))
    assert not s.is_won
    s.send_home(column(0))
    assert s.is_won


# --- timer ---

def test_timer_starts_with_the_first_move():
    clock = Clock()
    s = session(deal(1), clock)
    clock.now += 50
    assert s.elapsed == 0
    s.play(Move(column(0), cell(0)))
    clock.now += 7
    assert s.elapsed == 7


def test_timer_pauses():
    clock = Clock()
    s = session(deal(1), clock)
    s.play(Move(column(0), cell(0)))
    clock.now += 5
    s.pause()
    s.pause()
    clock.now += 100
    assert s.elapsed == 5
    s.resume()
    s.resume()
    clock.now += 2
    assert s.elapsed == 7


def test_pausing_before_the_first_move_does_not_start_the_timer():
    clock = Clock()
    s = session(deal(1), clock)
    s.pause()
    s.resume()
    clock.now += 9
    assert s.elapsed == 0


def test_timer_stops_on_winning_and_resets_on_restart():
    clock = Clock()
    s = session(board("QS KS", foundations=(13, 13, 13, 11)), clock)
    s.play(Move(column(0), cell(0)))
    clock.now += 5
    s.send_home(column(0))
    s.send_home(cell(0))
    clock.now += 50
    assert s.is_won and s.elapsed == 5
    s.restart()
    clock.now += 50
    assert s.elapsed == 0


# --- choosing deals ---

def test_random_deals_are_in_range_and_winnable():
    picks = iter([11982, 5])
    assert random_deal_number(lambda low, high: next(picks)) == 5
    assert all(1 <= random_deal_number() <= MAX_DEAL for _ in range(100))
    assert len(IMPOSSIBLE_DEALS) == 8
