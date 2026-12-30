"""Best-first search for a winning line from any FreeCell position.

For speed the search works on a packed form of each position, not on Position:

- a column is a bytes object with one card per byte, playable card last;
- held cards are a sorted bytes object;
- the foundations are four bytes, the top rank of each suit.

A position's key joins the sorted columns, the held cards and the foundations.
Sorting makes positions that differ only in column or cell order share a key.
Solutions are rebuilt as ordinary moves by replaying them on a real Position.
"""

import enum
import time
from dataclasses import dataclass
from heapq import heappop, heappush

from .cards import is_red, suit
from .position import CELLS, COLUMNS, Move, Position, cell, column, foundation

# Limits memory as well as time: see the figures in PLAN.md.
DEFAULT_MAX_POSITIONS = 500_000

# How strongly each feature counts against a position when choosing what to try
# next. Chosen by measurement with benchmarks/bench_deals.py.
CARD_LEFT = 4  # each card not yet on a foundation
DISORDER = 2  # each card that is out of sequence or above a lower card
BURIED = 2  # each card on top of one that a foundation needs next
HELD = 3  # each occupied free cell
EMPTY_COLUMN = -3  # each empty column
STEP = 1  # each step taken so far, which favours shorter solutions

_END = 255  # separates the parts of a key
_SEPARATOR = bytes([_END])
_ONE = [bytes([card]) for card in range(52)]
_RED = [is_red(card) for card in range(52)]
_CHECK_CLOCK_EVERY = 128


class Status(enum.Enum):
    SOLVED = "solved"
    UNSOLVABLE = "proven unsolvable"
    GAVE_UP = "gave up"


@dataclass(frozen=True, slots=True)
class Result:
    status: Status
    moves: tuple[Move, ...]  # empty unless solved
    positions: int  # how many different positions were found
    seconds: float


def solve(start: Position, *, max_positions: int = DEFAULT_MAX_POSITIONS,
          max_seconds: float | None = None) -> Result:
    if max_positions < 1:
        raise ValueError("max_positions must be at least 1")
    if max_seconds is not None and max_seconds < 0:
        raise ValueError("max_seconds cannot be negative")
    began = time.monotonic()
    deadline = None if max_seconds is None else began + max_seconds

    def finish(status, moves=()):
        return Result(status, tuple(moves), len(parents), time.monotonic() - began)

    columns, held, tops = _pack(start)
    in_play = held + b"".join(columns)
    if len(set(in_play)) != len(in_play):
        raise ValueError("a card appears more than once")
    _, held, tops = _play_safe_cards(columns, held, tops)
    first = _key(columns, held, tops)
    parents: dict[bytes, bytes | None] = {first: None}
    if sum(tops) == 52:
        return finish(Status.SOLVED, _rebuild(start, [first]))

    shapes: dict[bytes, tuple[int, int]] = {b"": (0, 0)}
    queue = [(0, first, 0)]
    expanded = 0
    while queue:
        expanded += 1
        if deadline is not None and expanded % _CHECK_CLOCK_EVERY == 0:
            if time.monotonic() >= deadline:
                return finish(Status.GAVE_UP)
        _, key, steps = heappop(queue)
        steps += 1
        *columns, held, tops = key.split(_SEPARATOR)
        for _, _, _, columns, held, tops in _steps(columns, held, tops, shapes):
            _, held, tops = _play_safe_cards(columns, held, tops)
            columns.sort()
            child = _SEPARATOR.join((*columns, held, tops))
            if child in parents:
                continue
            if len(parents) >= max_positions:
                return finish(Status.GAVE_UP)
            parents[child] = key
            home = sum(tops)
            if home == 52:
                return finish(Status.SOLVED, _rebuild(start, _path(parents, child)))

            disorder = 0
            for cards in columns:
                shape = shapes.get(cards)
                if shape is None:
                    shape = shapes[cards] = _shape(cards)
                disorder += shape[1]
            buried = 0
            for s in range(4):
                if tops[s] < 13:
                    at = child.find(tops[s] * 4 + s)
                    buried += child.find(_END, at) - at - 1
            score = (CARD_LEFT * (52 - home) + DISORDER * disorder + BURIED * buried
                     + HELD * len(held) + EMPTY_COLUMN * columns.count(b"")
                     + STEP * steps)
            heappush(queue, (score, child, steps))
    return finish(Status.UNSOLVABLE)


def _pack(position):
    columns = [bytes(cards) for cards in position.columns]
    held = bytes(sorted(c for c in position.cells if c is not None))
    return columns, held, bytes(position.foundations)


def _key(columns, held, tops):
    return _SEPARATOR.join((*sorted(columns), held, tops))


def _shape(cards):
    """Length of the movable run at the end of a column, and how disordered it is."""
    run = 1
    while (run < len(cards) and cards[-run - 1] // 4 == cards[-run] // 4 + 1
           and _RED[cards[-run - 1]] != _RED[cards[-run]]):
        run += 1
    disorder = 0
    lowest = cards[0] // 4
    for below, card in zip(cards, cards[1:]):
        r = card // 4
        if r > lowest:
            disorder += 1
        else:
            lowest = r
        if below // 4 != r + 1 or _RED[below] == _RED[card]:
            disorder += 1
    return run, disorder


def _raise_top(tops, s):
    return tops[:s] + bytes([tops[s] + 1]) + tops[s + 1:]


def _steps(columns, held, tops, shapes):
    """Every useful move, as (source, dest, count, columns, held, tops).

    A source or dest from 0 to 7 is a column. For any other source or dest,
    source is None for a card from a free cell, and dest is "cell" or
    "foundation"; count is then the card itself. Between them the moves cover
    every single-card move except those leading to an equivalent position, so
    running out of moves proves a position can't be won.
    """
    found = []
    room = CELLS - len(held)
    empties = columns.count(b"")
    empty = columns.index(b"") if empties else None
    most = (room + 1) << empties
    targets = [(j, cards[-1]) for j, cards in enumerate(columns) if cards]

    for i, cards in enumerate(columns):
        if not cards:
            continue
        card = cards[-1]
        r = card >> 2
        s = card & 3
        if tops[s] == r:
            after = columns.copy()
            after[i] = cards[:-1]
            found.append((i, "foundation", card, after, held, _raise_top(tops, s)))
        shape = shapes.get(cards)
        if shape is None:
            shape = shapes[cards] = _shape(cards)
        run = shape[0]
        for j, target in targets:
            # Only one run length can fit: the one whose top card is next in rank.
            count = (target >> 2) - r
            if (0 < count <= run and count <= most
                    and _RED[cards[-count]] != _RED[target]):
                after = columns.copy()
                after[i] = cards[:-count]
                after[j] += cards[-count:]
                found.append((i, j, count, after, held, tops))
        if empties:
            # Moving a whole column would only swap it with the empty one.
            for count in range(1, min(run, most >> 1, len(cards) - 1) + 1):
                after = columns.copy()
                after[i] = cards[:-count]
                after[empty] = cards[-count:]
                found.append((i, empty, count, after, held, tops))
        if room:
            after = columns.copy()
            after[i] = cards[:-1]
            now_held = bytes(sorted(held + _ONE[card]))
            found.append((i, "cell", card, after, now_held, tops))

    for card in held:
        rest = held.replace(_ONE[card], b"", 1)
        r = card >> 2
        s = card & 3
        if tops[s] == r:
            found.append((None, "foundation", card, columns.copy(), rest,
                          _raise_top(tops, s)))
        for j, target in targets:
            if target >> 2 == r + 1 and _RED[target] != _RED[card]:
                after = columns.copy()
                after[j] += _ONE[card]
                found.append((None, j, card, after, rest, tops))
        if empties:
            after = columns.copy()
            after[empty] = _ONE[card]
            found.append((None, empty, card, after, rest, tops))
    return found


def _play_safe_cards(columns, held, tops):
    """Play every card that can go to a foundation without ever being missed.

    A card is safe once any card that could be placed on it could go to its own
    foundation instead: both suits of the other colour are within two ranks
    below, and the other suit of the same colour within three. Changes columns
    in place and returns the cards played, the held cards and the foundations.
    """
    played = []
    again = True
    while again:
        again = False
        for i, cards in enumerate(columns):
            while cards and _is_safe(cards[-1], tops):
                card = cards[-1]
                played.append(card)
                tops = _raise_top(tops, card & 3)
                cards = columns[i] = cards[:-1]
                again = True
        for card in held:
            if _is_safe(card, tops):
                played.append(card)
                tops = _raise_top(tops, card & 3)
                held = held.replace(_ONE[card], b"", 1)
                again = True
    return played, held, tops


def _is_safe(card, tops):
    r = card >> 2
    s = card & 3
    if tops[s] != r:
        return False
    if s == 0 or s == 3:
        return tops[1] >= r - 1 and tops[2] >= r - 1 and tops[3 - s] >= r - 2
    return tops[0] >= r - 1 and tops[3] >= r - 1 and tops[3 - s] >= r - 2


def _path(parents, key):
    path = []
    while key is not None:
        path.append(key)
        key = parents[key]
    return path[::-1]


def _rebuild(position, path):
    """Turn a path of keys into moves that are legal from position."""
    moves = []

    def play(move):
        nonlocal position
        position = position.apply(move)
        moves.append(move)

    def play_home(cards):
        for card in cards:
            play(Move(_find(position, card), foundation(suit(card))))

    columns, held, tops = _pack(position)
    play_home(_play_safe_cards(columns, held, tops)[0])
    for wanted in path[1:]:
        columns, held, tops = _pack(position)
        for source, dest, count, columns, held, tops in _steps(columns, held, tops, {}):
            safe, held, tops = _play_safe_cards(columns, held, tops)
            if _key(columns, held, tops) == wanted:
                break
        else:
            raise AssertionError("solution does not replay")
        if source is None or dest == "cell" or dest == "foundation":
            card, count = count, 1
            origin = _find(position, card)
        else:
            origin = column(source)
        if dest == "cell":
            target = cell(position.cells.index(None))
        elif dest == "foundation":
            target = foundation(suit(card))
        else:
            target = column(dest)
        play(Move(origin, target, count))
        play_home(safe)
    return moves


def _find(position, card):
    """Where a playable card is."""
    if card in position.cells:
        return cell(position.cells.index(card))
    for i in range(COLUMNS):
        if position.columns[i][-1:] == (card,):
            return column(i)
    raise AssertionError("card is not playable")
