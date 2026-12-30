"""Everything about playing one deal that doesn't depend on how it is shown."""

import time
from typing import NamedTuple

from .cards import suit
from .deals import deal
from .game import Game
from .position import (
    CELLS, COLUMNS, SUIT_COUNT, Move, Place, Position, cell, column, foundation,
)

TOP_ROW = [cell(i) for i in range(CELLS)] + [foundation(i) for i in range(SUIT_COUNT)]
COLUMN_ROW = [column(i) for i in range(COLUMNS)]


class Selection(NamedTuple):
    """The last count cards at a place. An empty place counts as one card."""
    place: Place
    count: int


class Session:
    def __init__(self, deal_number: int, clock=time.monotonic, auto_play=False):
        self.deal_number = deal_number
        self.auto_play = auto_play  # whether safe cards go home by themselves
        self._clock = clock
        self._begin()

    def _begin(self):
        self._game = Game(deal(self.deal_number))
        self.selection: Selection | None = None
        self._started = False
        self._paused = False
        self._banked = 0.0  # time played before the clock last started running
        self._running_since: float | None = None

    @property
    def position(self) -> Position:
        return self._game.position

    @property
    def move_count(self) -> int:
        return self._game.move_count

    @property
    def automatic_cards(self) -> tuple[int, ...]:
        return self._game.automatic_cards

    @property
    def can_undo(self) -> bool:
        return self._game.can_undo

    @property
    def can_redo(self) -> bool:
        return self._game.can_redo

    @property
    def is_won(self) -> bool:
        return self.position.is_won()

    # --- moves ---

    def play(self, move: Move) -> None:
        self._game.play(move, self.auto_play)
        self.selection = None
        self._started = True
        self._update_clock()

    def click(self, place: Place, count: int = 1) -> bool:
        """Select cards, or move the selected cards here. True if cards moved."""
        chosen = Selection(place, count)
        previous, self.selection = self.selection, None
        if previous is not None:
            if previous.place == place and previous.count == count:
                return False
            move = Move(previous.place, place, previous.count)
            if self.position.is_legal(move):
                self.play(move)
                return True
        if self.position.cards_to_move(place, count) is not None:
            self.selection = chosen
        return False

    def send_home(self, place: Place) -> bool:
        """Move the playable card at place to its foundation, if it can go."""
        cards = self.position.cards_to_move(place, 1)
        if cards is None:
            return False
        move = Move(place, foundation(suit(cards[0])))
        if not self.position.is_legal(move):
            return False
        self.play(move)
        return True

    def targets(self, place: Place, count: int) -> list[Place]:
        """Everywhere the last count cards at place may go."""
        return [dest for dest in TOP_ROW + COLUMN_ROW
                if self.position.is_legal(Move(place, dest, count))]

    def undo(self) -> None:
        self.selection = None
        if self.can_undo:
            self._game.undo()
            self._update_clock()

    def redo(self) -> None:
        self.selection = None
        if self.can_redo:
            self._game.redo()
            self._update_clock()

    def restart(self) -> None:
        self._begin()

    # --- timer ---

    @property
    def elapsed(self) -> float:
        """Seconds played, from the first move until winning, less any pauses."""
        if self._running_since is None:
            return self._banked
        return self._banked + self._clock() - self._running_since

    def pause(self) -> None:
        self._paused = True
        self._update_clock()

    def resume(self) -> None:
        self._paused = False
        self._update_clock()

    def _update_clock(self):
        should_run = self._started and not self._paused and not self.is_won
        if should_run and self._running_since is None:
            self._running_since = self._clock()
        elif not should_run and self._running_since is not None:
            self._banked = self.elapsed
            self._running_since = None


def move_cursor(position: Position, at: Selection, direction: str) -> Selection:
    """Where the keyboard cursor goes from at: "left", "right", "up" or "down"."""
    row = COLUMN_ROW if at.place.kind == "column" else TOP_ROW
    slot = row.index(at.place)
    if direction in ("left", "right"):
        step = 1 if direction == "right" else -1
        return Selection(row[(slot + step) % len(row)], 1)
    if direction == "up" and row is COLUMN_ROW:
        if position.cards_to_move(at.place, at.count + 1) is not None:
            return Selection(at.place, at.count + 1)
        return Selection(TOP_ROW[slot], 1)
    if direction == "down":
        if row is TOP_ROW:
            return Selection(COLUMN_ROW[slot], 1)
        return Selection(at.place, max(1, at.count - 1))
    return at
