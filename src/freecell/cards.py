"""Cards as integers 0-51: (rank - 1) * 4 + suit, the order Microsoft deals use."""

CLUBS, DIAMONDS, HEARTS, SPADES = range(4)
RANKS = "A23456789TJQK"
SUITS = "CDHS"


def make_card(rank: int, suit: int) -> int:
    return (rank - 1) * 4 + suit


def rank(card: int) -> int:
    """1 for an ace up to 13 for a king."""
    return card // 4 + 1


def suit(card: int) -> int:
    return card % 4


def is_red(card: int) -> bool:
    return suit(card) in (DIAMONDS, HEARTS)


def card_name(card: int) -> str:
    """Two-character name such as "TD" for the ten of diamonds."""
    return RANKS[rank(card) - 1] + SUITS[suit(card)]


def parse_card(name: str) -> int:
    if len(name) != 2 or name[0] not in RANKS or name[1] not in SUITS:
        raise ValueError(f"not a card: {name!r}")
    return make_card(RANKS.index(name[0]) + 1, SUITS.index(name[1]))
