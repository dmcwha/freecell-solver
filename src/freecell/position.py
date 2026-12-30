"""An immutable FreeCell position and the rules for moving between positions."""

from dataclasses import dataclass
from typing import Literal, NamedTuple

from .cards import is_red, rank, suit

COLUMNS = 8
CELLS = 4
SUIT_COUNT = 4


class Place(NamedTuple):
    kind: Literal["column", "cell", "foundation"]
    index: int


def column(index: int) -> Place:
    return Place("column", index)


def cell(index: int) -> Place:
    return Place("cell", index)


def foundation(suit: int) -> Place:
    return Place("foundation", suit)


class Move(NamedTuple):
    source: Place
    dest: Place
    count: int = 1


class IllegalMove(ValueError):
    pass


def stacks_on(card: int, target: int) -> bool:
    """Whether card may be placed on target in a column."""
    return rank(card) + 1 == rank(target) and is_red(card) != is_red(target)


@dataclass(frozen=True, slots=True)
class Position:
    columns: tuple[tuple[int, ...], ...]  # the last card in each is playable
    cells: tuple[int | None, ...]
    foundations: tuple[int, ...]  # top rank per suit, 0 when empty

    def is_won(self) -> bool:
        return all(top == 13 for top in self.foundations)

    def is_legal(self, move: Move) -> bool:
        source, dest, count = move
        if source == dest or not (_exists(source) and _exists(dest)):
            return False
        cards = self._cards_to_move(source, count)
        if cards is None:
            return False
        if dest.kind == "column":
            target = self.columns[dest.index]
            if target and not stacks_on(cards[0], target[-1]):
                return False
            return count <= self._max_cards(to_empty_column=not target)
        if count != 1:
            return False
        if dest.kind == "cell":
            return source.kind == "column" and self.cells[dest.index] is None
        card = cards[0]
        return (suit(card) == dest.index
                and rank(card) == self.foundations[dest.index] + 1)

    def apply(self, move: Move) -> "Position":
        if not self.is_legal(move):
            raise IllegalMove(move)
        source, dest, count = move
        columns = list(self.columns)
        cells = list(self.cells)
        foundations = list(self.foundations)

        if source.kind == "column":
            cards = columns[source.index][-count:]
            columns[source.index] = columns[source.index][:-count]
        else:
            cards = (cells[source.index],)
            cells[source.index] = None

        if dest.kind == "column":
            columns[dest.index] += cards
        elif dest.kind == "cell":
            cells[dest.index] = cards[0]
        else:
            foundations[dest.index] += 1
        return Position(tuple(columns), tuple(cells), tuple(foundations))

    def legal_moves(self) -> list[Move]:
        """Every legal move, including equivalent ones such as each empty cell."""
        candidates = [
            Move(column(i), column(j), count)
            for i, cards in enumerate(self.columns)
            for count in range(1, len(cards) + 1)
            for j in range(COLUMNS)
        ]
        singles = [column(i) for i in range(COLUMNS)]
        candidates += [Move(s, cell(j)) for s in singles for j in range(CELLS)]
        candidates += [Move(cell(i), column(j))
                       for i in range(CELLS) for j in range(COLUMNS)]
        candidates += [Move(s, foundation(j))
                       for s in singles + [cell(i) for i in range(CELLS)]
                       for j in range(SUIT_COUNT)]
        return [m for m in candidates if self.is_legal(m)]

    def _cards_to_move(self, source: Place, count: int) -> tuple[int, ...] | None:
        """The cards a move would pick up, or None if they can't be picked up."""
        if source.kind == "cell":
            card = self.cells[source.index]
            return None if card is None or count != 1 else (card,)
        if source.kind == "foundation":
            return None
        cards = self.columns[source.index]
        if not 1 <= count <= len(cards):
            return None
        moving = cards[-count:]
        if not all(stacks_on(b, a) for a, b in zip(moving, moving[1:])):
            return None
        return moving

    def _max_cards(self, to_empty_column: bool) -> int:
        """How many cards can move at once by way of free cells and empty columns."""
        free = self.cells.count(None)
        empty = self.columns.count(())
        if to_empty_column:
            empty -= 1
        return (free + 1) * 2 ** empty


def _exists(place: Place) -> bool:
    size = {"column": COLUMNS, "cell": CELLS, "foundation": SUIT_COUNT}[place.kind]
    return 0 <= place.index < size
