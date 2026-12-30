import pytest

from freecell.cards import (
    CLUBS, DIAMONDS, HEARTS, SPADES, card_name, is_red, parse_card, rank, suit,
)


def test_known_cards():
    assert (rank(parse_card("AC")), suit(parse_card("AC"))) == (1, CLUBS)
    assert (rank(parse_card("TD")), suit(parse_card("TD"))) == (10, DIAMONDS)
    assert (rank(parse_card("KS")), suit(parse_card("KS"))) == (13, SPADES)


def test_names_round_trip_for_whole_deck():
    names = [card_name(c) for c in range(52)]
    assert len(set(names)) == 52
    assert [parse_card(n) for n in names] == list(range(52))


def test_colours():
    assert [is_red(parse_card("5" + s)) for s in "CDHS"] == [False, True, True, False]
    assert suit(parse_card("5H")) == HEARTS


@pytest.mark.parametrize("bad", ["", "A", "1C", "AX", "10H", "ACC"])
def test_rejects_bad_names(bad):
    with pytest.raises(ValueError):
        parse_card(bad)
