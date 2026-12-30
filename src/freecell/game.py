"""A game in progress: the current position with undo and redo."""

from .autoplay import next_safe_move
from .position import Move, Position


class Game:
    def __init__(self, start: Position):
        self._history = [start]
        self._current = 0

    @property
    def position(self) -> Position:
        return self._history[self._current]

    @property
    def move_count(self) -> int:
        return self._current

    @property
    def can_undo(self) -> bool:
        return self._current > 0

    @property
    def can_redo(self) -> bool:
        return self._current < len(self._history) - 1

    def play(self, move: Move, auto_play: bool = False) -> None:
        """Play a move, then any safe cards, all undone together as one."""
        after = self.position.apply(move)  # raises before history is touched
        if auto_play:
            while (safe := next_safe_move(after)) is not None:
                after = after.apply(safe)
        self._history[self._current + 1:] = [after]
        self._current += 1

    def undo(self) -> None:
        if not self.can_undo:
            raise IndexError("nothing to undo")
        self._current -= 1

    def redo(self) -> None:
        if not self.can_redo:
            raise IndexError("nothing to redo")
        self._current += 1
