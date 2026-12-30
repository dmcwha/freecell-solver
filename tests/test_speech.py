from helpers import board

from freecell.cards import parse_card
from freecell.position import Move, cell, column, foundation
from freecell.session import Selection
from freecell.speech import card_words, describe, describe_move


def test_cards():
    assert card_words(parse_card("AS")) == "ace of spades"
    assert card_words(parse_card("TD")) == "10 of diamonds"
    assert card_words(parse_card("QH")) == "queen of hearts"


BOARD = board("KC 7H 6S", cells="AS", foundations=(0, 0, 3, 0))


def test_places():
    assert describe(BOARD, Selection(column(0), 1)) == "6 of spades, column 1"
    assert describe(BOARD, Selection(column(0), 2)) == (
        "7 of hearts and 1 card on it, column 1")
    assert describe(BOARD, Selection(column(4), 1)) == "Empty, column 5"
    assert describe(BOARD, Selection(cell(0), 1)) == "ace of spades, free cell 1"
    assert describe(BOARD, Selection(foundation(2), 1)) == (
        "3 of hearts, hearts foundation")
    assert describe(BOARD, Selection(foundation(0), 1)) == "Empty, clubs foundation"


def test_moves():
    assert describe_move(BOARD, Move(column(0), cell(1))) == (
        "6 of spades to free cell 2")
    assert describe_move(BOARD, Move(column(0), column(3), 2)) == (
        "7 of hearts and 1 card on it to column 4")
    assert describe_move(board("KC", "QH"), Move(column(1), column(0))) == (
        "queen of hearts to king of clubs, column 1")
    assert describe_move(BOARD, Move(cell(0), foundation(3))) == (
        "ace of spades to spades foundation")
