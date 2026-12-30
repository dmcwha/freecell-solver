import pytest
from helpers import board

from freecell.background import SolverCrashed
from freecell.deals import deal
from freecell.guide import Guide
from freecell.position import Move, cell, column, foundation
from freecell.session import Session
from freecell.solver import Result, Status, solve


class FakeSolver:
    """Stands in for BackgroundSolver and answers when told to."""
    started = []

    def __init__(self, position):
        self.position, self.answer, self.cancelled = position, None, False
        FakeSolver.started.append(self)

    def poll(self):
        if isinstance(self.answer, Exception):
            raise self.answer
        return self.answer

    def cancel(self):
        self.cancelled = True


@pytest.fixture
def guide():
    FakeSolver.started = []
    return Guide(FakeSolver)


START = board("QS KS", foundations=(13, 13, 13, 11))
SOLUTION = (Move(column(0), cell(0)), Move(column(0), foundation(3)),
            Move(cell(0), foundation(3)))


def answer(guide, status, moves=()):
    FakeSolver.started[-1].answer = Result(status, moves, 1, 0.0)
    guide.update()


def test_solves_and_gives_the_next_move(guide):
    assert guide.verdict(START) is None
    guide.look_into(START)
    guide.update()
    assert guide.is_working and guide.next_move(START) is None
    answer(guide, Status.SOLVED, SOLUTION)
    assert not guide.is_working
    assert guide.verdict(START) is Status.SOLVED
    assert guide.next_move(START) == SOLUTION[0]


def test_remembers_the_whole_solution(guide):
    guide.look_into(START)
    answer(guide, Status.SOLVED, SOLUTION)
    p = START
    for move in SOLUTION:
        assert guide.next_move(p) == move
        p = p.apply(move)
        guide.look_into(p)
    assert guide.verdict(p) is Status.SOLVED and guide.next_move(p) is None
    assert len(FakeSolver.started) == 1


@pytest.mark.parametrize("status", [Status.UNSOLVABLE, Status.GAVE_UP])
def test_remembers_bad_news(guide, status):
    guide.look_into(START)
    answer(guide, status)
    guide.look_into(START)
    assert guide.verdict(START) is status
    assert len(FakeSolver.started) == 1


def test_a_new_position_replaces_the_old_search(guide):
    guide.look_into(START)
    guide.look_into(START)
    assert len(FakeSolver.started) == 1
    guide.look_into(START.apply(SOLUTION[0]))
    assert [s.cancelled for s in FakeSolver.started] == [True, False]


def test_a_crash_counts_as_giving_up(guide):
    guide.look_into(START)
    FakeSolver.started[-1].answer = SolverCrashed()
    guide.update()
    assert guide.verdict(START) is Status.GAVE_UP
    assert FakeSolver.started[-1].cancelled


def test_stop(guide):
    guide.stop()
    guide.look_into(START)
    guide.stop()
    assert FakeSolver.started[-1].cancelled and not guide.is_working


@pytest.mark.parametrize("auto_play", [True, False])
@pytest.mark.parametrize("number", [1, 5, 617])
def test_following_the_guide_wins_without_solving_again(guide, number, auto_play):
    s = Session(number, auto_play=auto_play)
    guide.look_into(s.position)
    result = solve(deal(number))
    answer(guide, result.status, result.moves)
    while not s.is_won:
        s.play(guide.next_move(s.position))
    assert len(FakeSolver.started) == 1
