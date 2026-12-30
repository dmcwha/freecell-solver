"""Describes the table in words, for screen readers."""

from .cards import rank, suit
from .position import Move, Place, Position
from .session import Selection

_RANKS = {1: "ace", 11: "jack", 12: "queen", 13: "king"}
_SUITS = ("clubs", "diamonds", "hearts", "spades")


def card_words(card: int) -> str:
    return f"{_RANKS.get(rank(card), rank(card))} of {_SUITS[suit(card)]}"


def place_words(place: Place) -> str:
    if place.kind == "foundation":
        return f"{_SUITS[place.index]} foundation"
    return f"{'free cell' if place.kind == 'cell' else 'column'} {place.index + 1}"


def describe(position: Position, at: Selection) -> str:
    return f"{_cards_words(position, at) or 'Empty'}, {place_words(at.place)}"


def describe_move(position: Position, move: Move) -> str:
    """Describe a move about to be made from position."""
    target = place_words(move.dest)
    if move.dest.kind == "column" and position.columns[move.dest.index]:
        target = f"{card_words(position.columns[move.dest.index][-1])}, {target}"
    return f"{_cards_words(position, Selection(move.source, move.count))} to {target}"


def _cards_words(position, at):
    place, count = at
    if place.kind == "foundation":
        top = position.foundations[place.index]
        return card_words((top - 1) * 4 + place.index) if top else ""
    if place.kind == "cell":
        card = position.cells[place.index]
        return "" if card is None else card_words(card)
    cards = position.columns[place.index]
    if not cards:
        return ""
    on_top = count - 1
    extra = f" and {on_top} card{'s' if on_top > 1 else ''} on it" if on_top else ""
    return card_words(cards[-count]) + extra
