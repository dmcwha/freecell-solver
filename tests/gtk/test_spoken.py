from conftest import pump

from freecell.position import Move, cell, column
from freecell.game import Game
from helpers import board as make_board
from test_board import click, press
from test_window import act


def test_moving_around_and_playing_with_the_keyboard(window):
    b = window.board
    press(b, "Right")
    assert b.last_spoken == "9 of clubs, column 2"
    press(b, "space")
    assert b.last_spoken == "Selected 9 of clubs, column 2"
    press(b, "space")
    assert b.last_spoken == "Nothing selected"
    press(b, "space", "Up", "space")
    assert b.last_spoken == "9 of clubs to free cell 2"
    act(window, "undo")
    assert b.last_spoken == "Undone"
    act(window, "redo")
    assert b.last_spoken == "Redone"


def test_automatic_cards_are_mentioned(window):
    b = window.board
    b.session._game = Game(make_board("5D 2S AS 9H"))
    click(b, column(0))
    click(b, cell(0))
    assert b.last_spoken == "9 of hearts to free cell 1, then 2 cards to foundations"


def test_hints_and_new_deals(window):
    b = window.board
    b.show_hint(Move(column(0), cell(0)))
    assert b.last_spoken == "Hint: 6 of spades to free cell 1"
    act(window, "restart")
    assert b.last_spoken == "Deal 1"


def test_dead_ends(window):
    window.board.session._game = Game(make_board("KS", foundations=(13, 13, 13, 11)))
    act(window, "dead-ends")
    assert pump(lambda: window.board.last_spoken == "You can’t win from here", 20)
