import pytest
from hypothesis import given, strategies as st

from freecell.deals import deal
from freecell.game import Game
from freecell.position import IllegalMove, Move, cell, column


def test_new_game():
    g = Game(deal(1))
    assert g.position == deal(1)
    assert g.move_count == 0
    assert not g.can_undo and not g.can_redo


def test_undo_and_redo():
    g = Game(deal(1))
    g.play(Move(column(0), cell(0)))
    after = g.position
    assert g.move_count == 1
    g.undo()
    assert g.position == deal(1) and g.move_count == 0
    g.redo()
    assert g.position == after and g.move_count == 1


def test_new_move_discards_redo():
    g = Game(deal(1))
    g.play(Move(column(0), cell(0)))
    g.undo()
    g.play(Move(column(1), cell(0)))
    assert not g.can_redo


def test_illegal_move_changes_nothing():
    g = Game(deal(1))
    g.play(Move(column(0), cell(0)))
    g.undo()
    with pytest.raises(IllegalMove):
        g.play(Move(column(0), column(1)))
    assert g.position == deal(1) and g.can_redo


def test_nothing_to_undo_or_redo():
    g = Game(deal(1))
    with pytest.raises(IndexError):
        g.undo()
    with pytest.raises(IndexError):
        g.redo()


def all_cards(p):
    cards = [c for col in p.columns for c in col]
    cards += [c for c in p.cells if c is not None]
    cards += [(r - 1) * 4 + s for s, top in enumerate(p.foundations)
              for r in range(1, top + 1)]
    return sorted(cards)


@given(st.integers(1, 1_000_000), st.data())
def test_random_play_keeps_the_rules(number, data):
    g = Game(deal(number))
    seen = [g.position]
    for _ in range(data.draw(st.integers(0, 40))):
        moves = g.position.legal_moves()
        if not moves:
            break
        assert len(set(moves)) == len(moves)
        assert all(g.position.is_legal(m) for m in moves)
        g.play(data.draw(st.sampled_from(moves)))
        assert all_cards(g.position) == list(range(52))
        seen.append(g.position)
    for expected in reversed(seen[:-1]):
        g.undo()
        assert g.position == expected
    for expected in seen[1:]:
        g.redo()
        assert g.position == expected
