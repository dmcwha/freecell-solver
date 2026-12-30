import random

import pytest
from helpers import board
from hypothesis import given, settings, strategies as st

from freecell.cards import SPADES, make_card
from freecell.deals import deal
from freecell.position import Move, Position, column, foundation
from freecell.solver import Status, solve


def check_solution(start, result):
    """Replay through the real rules, which raise if any move is illegal."""
    assert result.status is Status.SOLVED
    position = start
    for move in result.moves:
        position = position.apply(move)
    assert position.is_won()


# --- small positions ---

def test_finished_game_needs_no_moves():
    result = solve(board(foundations=(13, 13, 13, 13)))
    assert result.status is Status.SOLVED
    assert result.moves == ()


def test_one_card_left():
    result = solve(board("KS", foundations=(13, 13, 13, 12)))
    assert result.moves == (Move(column(0), foundation(SPADES)),)


def test_digs_out_a_buried_card():
    start = board("QS KS", foundations=(13, 13, 13, 11))
    check_solution(start, solve(start))


def test_uses_cards_in_free_cells():
    start = board("QD", cells="KS QS KD", foundations=(13, 11, 13, 11))
    check_solution(start, solve(start))


def test_proves_a_position_unsolvable():
    # The queen of spades is missing, so spades can never be finished.
    result = solve(board("KS", foundations=(13, 13, 13, 11)))
    assert result.status is Status.UNSOLVABLE
    assert result.moves == ()


def test_rejects_duplicate_cards():
    with pytest.raises(ValueError, match="more than once"):
        solve(board("KS", cells="KS", foundations=(13, 13, 13, 12)))


# --- compared with an exhaustive search ---

def small_board(seed):
    """A cramped endgame, made harder by blockers so that some can't be won.

    Blockers are low cards already counted as home. They can never be played,
    and are too low for the cards still in play to interact with.
    """
    rng = random.Random(seed)
    tops = [rng.choice([10, 11, 11]) for _ in range(4)]
    cards = [make_card(r, s) for s in range(4) for r in range(tops[s] + 1, 14)]
    rng.shuffle(cards)
    blockers = [make_card(r, s) for r in (1, 3, 5) for s in range(4)]
    piles = rng.choice([1, 2, 3])
    columns = [tuple(cards[i::piles]) for i in range(piles)]
    columns += [(blockers.pop(),) for _ in range(8 - piles)]
    clogged = rng.choice([2, 3, 4])
    cells = [blockers.pop() for _ in range(clogged)] + [None] * (4 - clogged)
    return Position(tuple(columns), tuple(cells), tuple(tops))


def exhaustive_answer(start, limit=500):
    """True or False if start can be won or not; None if there are too many positions."""
    def key(p):
        return (tuple(sorted(p.columns)),
                tuple(sorted(-1 if c is None else c for c in p.cells)),
                p.foundations)

    seen, todo = {key(start)}, [start]
    while todo:
        p = todo.pop()
        if p.is_won():
            return True
        for move in p.legal_moves():
            q = p.apply(move)
            if key(q) not in seen:
                if len(seen) >= limit:
                    return None
                seen.add(key(q))
                todo.append(q)
    return False


def test_agrees_with_exhaustive_search():
    answers = {True: 0, False: 0, None: 0}
    for seed in range(60):
        start = small_board(seed)
        expected = exhaustive_answer(start)
        answers[expected] += 1
        if expected is None:
            continue
        result = solve(start)
        if expected:
            check_solution(start, result)
        else:
            assert result.status is Status.UNSOLVABLE, seed
    # Guard against the generator drifting into testing only one outcome.
    assert answers[True] >= 10 and answers[False] >= 10, answers


# --- full deals ---

@pytest.mark.parametrize("number", [1, 2, 3, 4, 5, 617])
def test_solves_full_deals(number):
    check_solution(deal(number), solve(deal(number)))


@settings(max_examples=10, deadline=None)
@given(st.integers(1, 32000), st.randoms(use_true_random=False))
def test_solves_or_gives_up_honestly_from_mid_game(number, rng):
    p = deal(number)
    for _ in range(10):
        moves = p.legal_moves()
        if not moves:
            break  # stuck already, which the solver must cope with too
        p = p.apply(rng.choice(moves))
    result = solve(p, max_positions=3000)
    if result.status is Status.SOLVED:
        check_solution(p, result)
    else:
        assert result.moves == ()


def test_proves_a_full_deal_unsolvable():
    assert solve(deal(781948)).status is Status.UNSOLVABLE


def test_same_position_gives_same_answer():
    assert solve(deal(1)).moves == solve(deal(1)).moves


# --- limits ---

def test_position_limit():
    result = solve(deal(11982), max_positions=500)
    assert result.status is Status.GAVE_UP
    assert result.moves == ()
    assert result.positions <= 500


def test_time_limit():
    result = solve(deal(11982), max_seconds=0.2)
    assert result.status is Status.GAVE_UP
    assert 0.2 <= result.seconds < 2


@pytest.mark.parametrize("limits", [{"max_positions": 0}, {"max_seconds": -1}])
def test_rejects_nonsense_limits(limits):
    with pytest.raises(ValueError):
        solve(deal(1), **limits)


# --- slow ---

# The only unsolvable deals from 1 to 1,000,000, as found by other solvers.
@pytest.mark.slow
@pytest.mark.parametrize("number", [
    11982, 146692, 186216, 455889, 495505, 512118, 517776, 781948])
def test_proves_known_impossible_deals(number):
    assert solve(deal(number)).status is Status.UNSOLVABLE


@pytest.mark.slow
@pytest.mark.parametrize("first", range(1, 1001, 100))
def test_solves_first_thousand_deals(first):
    for number in range(first, first + 100):
        check_solution(deal(number), solve(deal(number)))
