import time

import pytest

from freecell.background import BackgroundSolver, SolverCrashed
from freecell.deals import deal
from freecell.solver import Status, solve


def test_gives_the_same_answer_as_solving_directly():
    with BackgroundSolver(deal(1)) as solver:
        assert solver.wait(timeout=60).moves == solve(deal(1)).moves


def test_poll_does_not_block():
    with BackgroundSolver(deal(11982)) as solver:
        started = time.monotonic()
        assert solver.poll() is None
        assert time.monotonic() - started < 0.1


def test_wait_can_time_out():
    with BackgroundSolver(deal(11982)) as solver:
        assert solver.wait(timeout=0.1) is None


def test_result_can_be_read_again():
    with BackgroundSolver(deal(1)) as solver:
        assert solver.wait(timeout=60) is solver.poll()


def test_passes_limits_on():
    with BackgroundSolver(deal(11982), max_positions=100) as solver:
        assert solver.wait(timeout=60).status is Status.GAVE_UP


def test_cancel_stops_the_process_promptly():
    solver = BackgroundSolver(deal(11982))
    started = time.monotonic()
    solver.cancel()
    assert time.monotonic() - started < 2
    assert not solver.is_running
    assert solver.poll() is None
    solver.cancel()  # harmless a second time


def test_reports_a_crash_instead_of_waiting_forever():
    with BackgroundSolver(deal(11982)) as solver:
        solver._process.kill()
        with pytest.raises(SolverCrashed):
            solver.wait(timeout=10)
