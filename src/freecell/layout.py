"""Where cards sit on a board of a given size, and what is at a given point."""

from collections.abc import Iterable
from typing import NamedTuple

from .position import CELLS, COLUMNS, Place, Position
from .session import COLUMN_ROW, TOP_ROW

ASPECT = 1.4  # usual card height / width
GAP = 0.12  # between columns and around the edge, as a share of card width
FAN = 0.27  # how much of a covered card shows, as a share of card height
HEIGHT_IN_CARDS = 4.2  # leaves room for the top row and a typical column


class Rect(NamedTuple):
    x: float
    y: float
    width: float
    height: float


class Layout:
    def __init__(self, width: float, height: float, aspect: float = ASPECT):
        self.width = width
        self.height = height
        across = COLUMNS + GAP * (COLUMNS + 1)
        self.card_width = min(width / across, height / HEIGHT_IN_CARDS / aspect)
        self.card_height = self.card_width * aspect
        self.gap = self.card_width * GAP
        self._left = (width - self.card_width * across) / 2 + self.gap
        self._columns_y = self.gap + self.card_height + self.gap * 2

    def rect(self, position: Position, place: Place, count: int = 1) -> Rect:
        """The card that has count - 1 cards on top of it, or the empty place."""
        y = self.gap
        if place.kind == "column":
            size = len(position.columns[place.index])
            y = self._columns_y + max(0, size - count) * self._fan(size)
        return Rect(self._x(place), y, self.card_width, self.card_height)

    def hit(self, position: Position, x: float, y: float) -> tuple[Place, int] | None:
        """The place at a point, and how many cards from there to the end."""
        for place in TOP_ROW + COLUMN_ROW:
            left = self._x(place)
            if not left <= x < left + self.card_width:
                continue
            cards = len(position.columns[place.index]) if place.kind == "column" else 1
            for count in range(1, max(1, cards) + 1):
                top = self.rect(position, place, count).y
                if top <= y < top + self.card_height:
                    return place, count
        return None

    def drop(self, position: Position, x: float, y: float,
             allowed: Iterable[Place]) -> Place | None:
        """The allowed place that a card dragged to x, y covers most, if any."""
        best, most = None, 0.0
        for place in allowed:
            left = self._x(place)
            wide = min(x, left) + self.card_width - max(x, left)
            if place.kind == "column":  # anywhere down the column will do
                top, bottom = self._columns_y, self.height
            else:
                top, bottom = self.gap, self.gap + self.card_height
            high = min(y + self.card_height, bottom) - max(y, top)
            covered = max(0, wide) * max(0, high)
            if covered > most:
                best, most = place, covered
        return best

    def _x(self, place):
        slot = place.index + (CELLS if place.kind == "foundation" else 0)
        return self._left + slot * (self.card_width + self.gap)

    def _fan(self, size):
        """Distance between cards in a column, squeezed if it is a long one."""
        if size < 2:
            return 0
        room = self.height - self.gap - self.card_height - self._columns_y
        return min(self.card_height * FAN, room / (size - 1))
