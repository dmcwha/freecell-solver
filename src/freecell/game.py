"""A game in progress: the current position with undo and redo."""

from typing import NamedTuple

from .autoplay import next_safe_move
from .position import Move, Position


class _Entry(NamedTuple):
    position: Position
    move_count: int
    automatic_cards: tuple[int, ...]
    move: Move | None  # the player's move that led here


class Game:
    def __init__(self, start: Position):
        self._history = [_Entry(start, 0, (), None)]
        self._current = 0

    @property
    def position(self) -> Position:
        return self._history[self._current].position

    @property
    def move_count(self) -> int:
        """Moves made so far, including automatic ones."""
        return self._history[self._current].move_count

    @property
    def automatic_cards(self) -> tuple[int, ...]:
        """The cards that went home by themselves after the latest move."""
        return self._history[self._current].automatic_cards

    @property
    def can_undo(self) -> bool:
        return self._current > 0

    @property
    def can_redo(self) -> bool:
        return self._current < len(self._history) - 1

    def play(self, move: Move, auto_play: bool = False) -> None:
        """Play a move, then any safe cards, all undone together as one."""
        after = self.position.apply(move)  # raises before history is touched
        automatic = []
        if auto_play:
            while (safe := next_safe_move(after)) is not None:
                automatic += after.cards_to_move(safe.source, 1)
                after = after.apply(safe)
        entry = _Entry(after, self.move_count + 1 + len(automatic),
                       tuple(automatic), move)
        self._history[self._current + 1:] = [entry]
        self._current += 1

    @property
    def last_move(self) -> Move | None:
        """The player's move that led to the current position."""
        return self._history[self._current].move

    def record(self) -> tuple[list[tuple[Move, bool]], int]:
        """Every move with whether safe cards followed it, and how many are done.

        The rest of the moves are the ones that can be redone.
        """
        played = [(entry.move, bool(entry.automatic_cards))
                  for entry in self._history[1:]]
        return played, self._current

    def undo(self) -> None:
        if not self.can_undo:
            raise IndexError("nothing to undo")
        self._current -= 1

    def redo(self) -> None:
        if not self.can_redo:
            raise IndexError("nothing to redo")
        self._current += 1
