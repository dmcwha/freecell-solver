import pytest
from helpers import board
from hypothesis import given, strategies as st

from freecell.deals import deal
from freecell.layout import Layout
from freecell.position import cell, column, foundation

PLACES = ([cell(i) for i in range(4)] + [foundation(i) for i in range(4)]
          + [column(i) for i in range(8)])
sizes = st.tuples(st.integers(320, 4000), st.integers(300, 3000))


def middle(rect):
    return rect.x + rect.width / 2, rect.y + rect.height / 2


@given(sizes, st.sampled_from([1.4, 1.5]))
def test_everything_fits_without_overlapping(size, aspect):
    layout = Layout(*size, aspect)
    long = board("KS " * 19)  # the longest column possible: 6 dealt under a full run
    rects = [layout.rect(long, p) for p in PLACES]
    rects += [layout.rect(long, column(0), n) for n in range(1, 20)]
    for r in rects:
        assert r.x >= 0 and r.y >= 0
        assert r.x + r.width <= size[0] and r.y + r.height <= size[1]
    tops = [layout.rect(long, p) for p in PLACES[:8]]
    for a, b in zip(tops, tops[1:]):
        assert a.x + a.width < b.x
    assert tops[0].y + tops[0].height < layout.rect(long, column(1)).y


@given(sizes)
def test_every_card_can_be_clicked(size):
    layout, p = Layout(*size), deal(1)
    for i, cards in enumerate(p.columns):
        for count in range(1, len(cards) + 1):
            r = layout.rect(p, column(i), count)
            assert layout.hit(p, r.x + r.width / 2, r.y + 1) == (column(i), count)
        assert layout.hit(p, *middle(layout.rect(p, column(i)))) == (column(i), 1)


@pytest.mark.parametrize("place", PLACES)
def test_empty_places_can_be_clicked(place):
    layout, p = Layout(800, 600), board()
    assert layout.hit(p, *middle(layout.rect(p, place))) == (place, 1)


def test_cards_can_be_taller():
    for size in ((800, 600), (3000, 600)):
        layout = Layout(*size, aspect=1.5)
        assert layout.card_height / layout.card_width == pytest.approx(1.5)


def test_gaps_hit_nothing():
    layout = Layout(800, 600)
    assert layout.hit(deal(1), 1, 1) is None
    assert layout.hit(deal(1), 400, 599) is None


def test_cards_keep_their_shape():
    small, wide = Layout(400, 400), Layout(3000, 600)
    assert small.card_height / small.card_width == pytest.approx(
        wide.card_height / wide.card_width)


def test_drop_prefers_the_nearest_allowed_place():
    layout, p = Layout(800, 600), deal(1)
    r = layout.rect(p, column(2))
    nudged = r.x + r.width * 0.3
    everywhere = PLACES
    assert layout.drop(p, nudged, r.y, everywhere) == column(2)
    assert layout.drop(p, nudged, r.y, [column(3)]) == column(3)
    assert layout.drop(p, nudged, r.y, [column(6)]) is None


def test_can_drop_anywhere_down_a_short_column():
    layout, p = Layout(800, 600), board()
    r = layout.rect(p, column(2))
    assert layout.drop(p, r.x, 600 - r.height, PLACES) == column(2)
