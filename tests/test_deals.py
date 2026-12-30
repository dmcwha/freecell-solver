import pytest
from hypothesis import given, strategies as st

from freecell.cards import card_name
from freecell.deals import MAX_DEAL, deal

# Published Microsoft layouts, written row by row as they appear on the table.
DEAL_1 = """
JD 2D 9H JC 5D 7H 7C 5H
KD KC 9S 5S AD QC KH 3H
2S KS 9D QD JS AS AH 3C
4C 5C TS QH 4H AC 4D 7S
3S TD 4S TH 8H 2C JH 7D
6D 8S 8D QS 6C 3D 8C TC
6S 9C 2H 6H
"""
DEAL_617 = """
7D AD 5C 3S 5S 8C 2D AH
TD 7S QD AC 6D 8H AS KH
TH QC 3H 9D 6S 8D 3D TC
KD 5H 9S 3C 8S 7H 4D JS
4C QS 9C 9H 7C 6H 2C 2S
4S TS 2H 5D JC 6C JH QH
JD KS KC 4H
"""


def rows(position):
    return [
        [card_name(col[r]) for col in position.columns if r < len(col)]
        for r in range(7)
    ]


@pytest.mark.parametrize("number, layout", [(1, DEAL_1), (617, DEAL_617)])
def test_matches_microsoft_layout(number, layout):
    assert rows(deal(number)) == [line.split() for line in layout.split("\n") if line]


@given(st.integers(1, MAX_DEAL))
def test_every_deal_is_a_full_deck(number):
    p = deal(number)
    assert [len(c) for c in p.columns] == [7, 7, 7, 7, 6, 6, 6, 6]
    assert sorted(c for col in p.columns for c in col) == list(range(52))
    assert p.cells == (None,) * 4
    assert p.foundations == (0,) * 4


@pytest.mark.parametrize("bad", [0, -1, MAX_DEAL + 1])
def test_rejects_numbers_out_of_range(bad):
    with pytest.raises(ValueError):
        deal(bad)
