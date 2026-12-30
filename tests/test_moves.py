import pytest
from helpers import board

from freecell.cards import CLUBS, HEARTS, SPADES
from freecell.deals import deal
from freecell.position import IllegalMove, Move, cell, column, foundation


def illegal(position, move):
    assert not position.is_legal(move)
    assert move not in position.legal_moves()
    with pytest.raises(IllegalMove):
        position.apply(move)


def legal(position, move, expected):
    assert position.is_legal(move)
    assert move in position.legal_moves()
    assert position.apply(move) == expected


# --- single cards ---

def test_column_to_column():
    legal(board("9C 5H", "6S"), Move(column(0), column(1)), board("9C", "6S 5H"))


@pytest.mark.parametrize("target", ["6H", "6D", "7S", "5S", "4S"])
def test_column_needs_opposite_colour_one_higher(target):
    illegal(board("5H", target), Move(column(0), column(1)))


def test_any_card_can_go_to_an_empty_column():
    legal(board("9C 5H"), Move(column(0), column(3)), board("9C", "", "", "5H"))


def test_column_to_free_cell():
    legal(board("9C 5H"), Move(column(0), cell(0)), board("9C", cells="5H"))


def test_occupied_free_cell_is_refused():
    illegal(board("5H", cells="AC"), Move(column(0), cell(0)))


def test_free_cell_to_column():
    legal(board("6S", cells="5H"), Move(cell(0), column(0)), board("6S 5H"))


def test_moving_between_free_cells_is_refused():
    illegal(board(cells="5H"), Move(cell(0), cell(1)))


def test_empty_sources_are_refused():
    illegal(board("5H"), Move(column(1), column(0)))
    illegal(board("5H"), Move(cell(0), column(1)))


def test_moving_to_same_column_is_refused():
    illegal(board("6S 5H"), Move(column(0), column(0)))


# --- foundations ---

def test_ace_starts_its_own_foundation():
    legal(board("5H AS"), Move(column(0), foundation(SPADES)),
          board("5H", foundations=(0, 0, 0, 1)))
    illegal(board("5H AS"), Move(column(0), foundation(CLUBS)))


def test_foundation_builds_up_in_suit():
    p = board("3H", "2H", foundations=(0, 0, 1, 0))
    illegal(p, Move(column(0), foundation(HEARTS)))
    legal(p, Move(column(1), foundation(HEARTS)), board("3H", foundations=(0, 0, 2, 0)))


def test_free_cell_to_foundation():
    legal(board(cells="AH"), Move(cell(0), foundation(HEARTS)),
          board(foundations=(0, 0, 1, 0)))


def test_cards_cannot_leave_the_foundation():
    illegal(board("2S", foundations=(0, 0, 1, 0)), Move(foundation(HEARTS), column(0)))


# --- several cards at once ---

def test_moves_a_sequence():
    legal(board("KC 7H 6S 5D", "8C"), Move(column(0), column(1), 3),
          board("KC", "8C 7H 6S 5D"))


def test_refuses_a_broken_sequence():
    illegal(board("7H 6S 4D", "8C"), Move(column(0), column(1), 3))


def test_refuses_more_cards_than_the_column_holds():
    illegal(board("5D", "6S"), Move(column(0), column(1), 2))


@pytest.mark.parametrize("count", [0, -1])
def test_refuses_nonsense_counts(count):
    illegal(board("5D", "6S"), Move(column(0), column(1), count))


def test_only_columns_take_several_cards():
    p = board("3S 2H", foundations=(0, 0, 1, 0))
    illegal(p, Move(column(0), cell(0), 2))
    illegal(p, Move(column(0), foundation(HEARTS), 2))


RUN = "KH QS JH TS 9H 8S 7H 6S 5H 4S 3H 2S"


@pytest.mark.parametrize("free, empty, to_empty, limit", [
    (0, 0, False, 1),
    (1, 0, False, 2),
    (4, 0, False, 5),
    (0, 1, False, 2),
    (2, 1, False, 6),
    (1, 2, False, 8),
    (4, 1, True, 5),   # the empty target column cannot also be used as storage
    (1, 2, True, 4),
    (0, 1, True, 1),
])
def test_multi_card_limit(free, empty, to_empty, limit):
    cards = RUN.split()
    target = "" if to_empty else _card_above(cards[-limit])
    too_big_target = "" if to_empty else _card_above(cards[-limit - 1])
    blockers = 7 - empty if to_empty else 6 - empty
    if to_empty:
        cols = [RUN, *(["KC"] * (blockers))]
        dest = column(1 + blockers)
    else:
        cols = [RUN, target, *(["KC"] * blockers)]
        dest = column(1)
    cells = " ".join(["KC"] * (4 - free))
    assert board(*cols, cells=cells).is_legal(Move(column(0), dest, limit))
    if not to_empty:
        cols[1] = too_big_target
    illegal(board(*cols, cells=cells), Move(column(0), dest, limit + 1))


def _card_above(name):
    """A card of opposite colour and one rank higher."""
    ranks = "A23456789TJQK"
    return ranks[ranks.index(name[0]) + 1] + ("C" if name[1] in "HD" else "D")


# --- bad locations, wins and the opening deal ---

@pytest.mark.parametrize("dest", [column(8), column(-1), cell(4), cell(-1), foundation(4)])
def test_refuses_places_that_do_not_exist(dest):
    illegal(board("AC"), Move(column(0), dest))
    illegal(board("AC"), Move(dest, column(1)))


def test_applying_a_move_leaves_the_original_unchanged():
    p = board("9C 5H", "6S")
    p.apply(Move(column(0), column(1)))
    assert p == board("9C 5H", "6S")


def test_win_detection():
    nearly = board("KS", foundations=(13, 13, 13, 12))
    assert not nearly.is_won()
    assert nearly.apply(Move(column(0), foundation(SPADES))).is_won()


def test_opening_moves_of_deal_1():
    # Playable cards are 6S 9C 2H 6H 6C 3D 8C TC: none fit on each other.
    moves = deal(1).legal_moves()
    to_columns = {m for m in moves if m.dest.kind == "column"}
    to_cells = {m for m in moves if m.dest.kind == "cell"}
    assert to_columns == set()
    assert len(to_cells) == 8 * 4
    assert len(moves) == 32
