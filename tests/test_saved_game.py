import json

import pytest
from hypothesis import given, settings, strategies as st

from freecell.deals import deal
from freecell.position import Move, cell, column
from freecell.session import Session
from test_session import Clock


def reload(session, clock=None):
    return Session.load(json.loads(json.dumps(session.save())), clock=clock or Clock())


@settings(max_examples=30, deadline=None)
@given(st.integers(1, 1_000_000), st.randoms(use_true_random=False))
def test_everything_comes_back_including_undo_and_redo(number, rng):
    s = Session(number)
    for _ in range(rng.randrange(30)):
        moves = s.position.legal_moves()
        if not moves:
            break
        s.auto_play = rng.random() < 0.5
        s.play(rng.choice(moves))
    for _ in range(rng.randrange(5)):
        s.undo()
    copy = reload(s)
    for step in (Session.undo, Session.redo):
        while True:
            assert copy.position == s.position
            assert copy.move_count == s.move_count
            assert copy.automatic_cards == s.automatic_cards
            before = s.position
            step(s), step(copy)
            if s.position == before:
                break


def test_time_and_marks_come_back_and_the_timer_waits():
    clock = Clock()
    s = Session(5, clock=clock)
    s.play(Move(column(0), cell(0)))
    clock.now += 12
    s.assisted = s.counted = True
    copy = reload(s, clock)
    clock.now += 100
    assert copy.elapsed == 12  # paused until the window is ready
    copy.resume()
    clock.now += 3
    assert copy.elapsed == 15
    assert copy.assisted and copy.counted and copy.deal_number == 5


def test_an_untouched_deal():
    copy = reload(Session(7))
    assert copy.position == deal(7) and not copy.was_played


def test_was_played_even_if_everything_was_undone():
    s = Session(1)
    s.play(Move(column(0), cell(0)))
    s.undo()
    assert s.was_played


GOOD = {"deal": 1, "moves": [["column", 0, "cell", 0, 1, False]], "current": 1,
        "elapsed": 1.0, "assisted": False, "counted": False}


@pytest.mark.parametrize("change", [
    {"deal": 0}, {"deal": "1"}, {"deal": None}, {"moves": None}, {"moves": [[]]},
    {"moves": [["column", 0, "column", 1, 1, False]]}, {"current": 2}, {"current": -1},
    {"elapsed": "x"}, {"elapsed": -1}, {"elapsed": float("nan")},
    {"moves": [["pocket", 0, "cell", 0, 1, False]]},
    {"moves": [["column", "0", "cell", 0, 1, False]]}])
def test_a_nonsense_save_is_refused(change):
    Session.load(GOOD)
    with pytest.raises(ValueError):
        Session.load(GOOD | change)
    with pytest.raises(ValueError):
        Session.load({})
