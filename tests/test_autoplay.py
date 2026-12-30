import pytest
from helpers import board
from hypothesis import given, settings, strategies as st

from freecell.autoplay import next_safe_move
from freecell.cards import parse_card
from freecell.deals import deal
from freecell.position import Move, cell, column, foundation
from freecell.session import Session
from freecell.solver import Status, solve
from freecell.game import Game


def test_aces_and_ready_twos_are_safe():
    assert next_safe_move(board("5H AS")) == Move(column(0), foundation(3))
    assert next_safe_move(board("5H", cells="2S", foundations=(0, 0, 0, 1))) == (
        Move(cell(0), foundation(3)))


@pytest.mark.parametrize("foundations, safe", [
    ((0, 0, 2, 1), False),  # the two of clubs may still need the three of hearts
    ((1, 0, 2, 0), False),
    ((1, 0, 2, 1), True),
])
def test_a_card_is_kept_while_another_may_need_it(foundations, safe):
    assert (next_safe_move(board("3H", foundations=foundations)) is not None) is safe


def test_nothing_safe():
    assert next_safe_move(board("5H")) is None
    assert next_safe_move(board(foundations=(13, 13, 13, 13))) is None


def playing(position, auto_play=True):
    s = Session(1, auto_play=auto_play)
    s._game = Game(position)
    return s


def test_safe_cards_follow_a_move_and_each_adds_to_the_count():
    s = playing(board("2S AS 9H", "3D"))
    s.play(Move(column(0), cell(0)))
    assert s.position == board("", "3D", cells="9H", foundations=(0, 0, 0, 2))
    assert s.move_count == 3
    assert s.automatic_cards == (parse_card("AS"), parse_card("2S"))
    s.undo()  # one undo takes back the move and everything that followed it
    assert s.position == board("2S AS 9H", "3D")
    assert s.move_count == 0 and s.automatic_cards == () and not s.can_undo
    s.redo()
    assert s.position.foundations == (0, 0, 0, 2)
    assert s.move_count == 3


def test_safe_cards_stay_put_when_switched_off():
    s = playing(board("2S AS 9H"), auto_play=False)
    s.play(Move(column(0), cell(0)))
    assert s.position.foundations == (0, 0, 0, 0)


def test_finishes_a_won_game():
    s = playing(board("KS QS 9H", "KH QH JH TH", cells="KC KD",
                      foundations=(12, 12, 8, 11)))
    s.play(Move(column(0), foundation(2)))
    assert s.is_won


@settings(max_examples=5, deadline=None)
@given(st.integers(1, 32000))
def test_safe_moves_never_spoil_a_deal(number):
    if solve(deal(number), max_positions=20000).status is not Status.SOLVED:
        return
    p = deal(number)
    while (move := next_safe_move(p)) is not None:
        p = p.apply(move)
    assert solve(p).status is Status.SOLVED
