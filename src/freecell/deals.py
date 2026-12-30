"""Numbered deals matching Microsoft FreeCell."""

from .position import CELLS, COLUMNS, SUIT_COUNT, Position

MAX_DEAL = 1_000_000


def deal(number: int) -> Position:
    if not 1 <= number <= MAX_DEAL:
        raise ValueError(f"deal number must be from 1 to {MAX_DEAL}")
    # Reproduces the shuffle in Microsoft's C runtime rand().
    seed = number
    deck = list(range(52))
    columns: list[list[int]] = [[] for _ in range(COLUMNS)]
    for dealt in range(52):
        seed = (seed * 214013 + 2531011) % 2**31
        pick = (seed >> 16) % len(deck)
        deck[pick], deck[-1] = deck[-1], deck[pick]
        columns[dealt % COLUMNS].append(deck.pop())
    return Position(tuple(map(tuple, columns)), (None,) * CELLS, (0,) * SUIT_COUNT)
