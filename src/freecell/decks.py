"""The card designs to choose from."""

from typing import NamedTuple


class Deck(NamedTuple):
    label: str
    aspect: float  # card height / width
    has_pictures: bool  # drawn from picture files rather than in code


DECKS = {
    "basic": Deck("Basic", 1.4, False),
    "kennard": Deck("Kennard", 1.4, True),
    "fomin": Deck("Fomin", 1.5, True),
}
