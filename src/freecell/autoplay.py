"""Cards that can go to a foundation without ever being missed."""

from .cards import suit
from .position import CELLS, COLUMNS, Move, Position, cell, column, foundation


def is_safe(card: int, tops) -> bool:
    """Whether card can go home now and never be needed in a column again.

    That holds once any card that could be placed on it could go to its own
    foundation instead: both suits of the other colour are within two ranks
    below, and the other suit of the same colour within three.
    """
    r = card >> 2
    s = card & 3
    if tops[s] != r:
        return False
    if s == 0 or s == 3:
        return tops[1] >= r - 1 and tops[2] >= r - 1 and tops[3 - s] >= r - 2
    return tops[0] >= r - 1 and tops[3] >= r - 1 and tops[3 - s] >= r - 2


def next_safe_move(position: Position) -> Move | None:
    for place in [column(i) for i in range(COLUMNS)] + [cell(i) for i in range(CELLS)]:
        cards = position.cards_to_move(place, 1)
        if cards is not None and is_safe(cards[0], position.foundations):
            return Move(place, foundation(suit(cards[0])))
    return None
