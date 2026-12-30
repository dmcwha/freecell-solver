"""Works out what to do next, remembering every solution and dead end found."""

from .background import BackgroundSolver, SolverCrashed
from .position import Move, Position
from .solver import Status


class Guide:
    """Looks into one position at a time. Call update() regularly meanwhile."""

    def __init__(self, start_solver=BackgroundSolver):
        self._start_solver = start_solver
        self._solver = None
        self._position: Position | None = None  # the one being looked into
        self._verdicts: dict[Position, Status] = {}
        self._next: dict[Position, Move] = {}

    @property
    def is_working(self) -> bool:
        return self._solver is not None

    def verdict(self, position: Position) -> Status | None:
        """Whether position can be won, or None if that isn't known yet."""
        return self._verdicts.get(position)

    def next_move(self, position: Position) -> Move | None:
        """The next move of a solution that passes through position, if known."""
        return self._next.get(position)

    def look_into(self, position: Position) -> None:
        """Start solving position, instead of any other, unless it is known."""
        if self._solver is not None and self._position == position:
            return
        self.stop()
        if position not in self._verdicts:
            self._position = position
            self._solver = self._start_solver(position)

    def update(self) -> None:
        """Take in the solver's answer if it has one."""
        if self._solver is None:
            return
        try:
            result = self._solver.poll()
        except SolverCrashed:
            self._verdicts[self._position] = Status.GAVE_UP
            self.stop()
            return
        if result is None:
            return
        position = self._position
        self._verdicts[position] = result.status
        for move in result.moves:
            self._next[position] = move
            position = position.apply(move)
            self._verdicts[position] = Status.SOLVED
        self.stop()

    def stop(self) -> None:
        if self._solver is not None:
            self._solver.cancel()
        self._solver = self._position = None
