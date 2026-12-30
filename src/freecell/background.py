"""Runs the solver in its own process, so a window stays responsive meanwhile."""

import multiprocessing

from .position import Position
from .solver import Result, solve

# Start a fresh interpreter: copying a process that is running GTK is unsafe.
_context = multiprocessing.get_context("spawn")


class SolverCrashed(RuntimeError):
    pass


class BackgroundSolver:
    """Solves one position. Takes the same limits as solve()."""

    def __init__(self, position: Position, **limits):
        self._result: Result | None = None
        self._cancelled = False
        self._answer, sender = _context.Pipe(duplex=False)
        self._process = _context.Process(
            target=_work, args=(sender, position, limits), daemon=True)
        self._process.start()
        sender.close()  # so that a crash shows up as the end of the pipe

    @property
    def is_running(self) -> bool:
        return self._process.is_alive()

    def poll(self) -> Result | None:
        """The result if it is ready, without waiting."""
        return self.wait(timeout=0)

    def wait(self, timeout: float | None = None) -> Result | None:
        """The result, or None if cancelled or not ready within timeout seconds."""
        if self._result is None and not self._cancelled and self._answer.poll(timeout):
            try:
                self._result = self._answer.recv()
            except EOFError:
                raise SolverCrashed("the solver stopped unexpectedly") from None
        return self._result

    def cancel(self) -> None:
        """Stop solving and free the process. Harmless once finished."""
        if self._cancelled:
            return
        self._cancelled = True
        self._process.kill()
        self._process.join()
        self._answer.close()

    def __enter__(self):
        return self

    def __exit__(self, *exc_info):
        self.cancel()


def _work(sender, position, limits):
    sender.send(solve(position, **limits))
