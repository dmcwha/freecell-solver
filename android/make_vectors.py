"""Writes what the Python version does, for the Java version to be compared with.

Run from the project folder after changing the rules: PYTHONPATH=src python3
android/make_vectors.py. A test fails if the files are out of date.

Places are c0-c7 (columns), f0-f3 (free cells) and h0-h3 (foundations). A move is
source>dest, followed by xN for N cards. A position is its columns, free cells and
top foundation ranks.
"""

import random
import sys
from pathlib import Path

from freecell.autoplay import next_safe_move
from freecell.cards import card_name
from freecell.deals import IMPOSSIBLE_DEALS, MAX_DEAL, deal
from freecell.game import Game
from freecell.solver import solve

FOLDER = Path(__file__).parent / "core/src/test/resources"
LETTERS = {"column": "c", "cell": "f", "foundation": "h"}


def place_text(place):
    return f"{LETTERS[place.kind]}{place.index}"


def move_text(move):
    count = f"x{move.count}" if move.count > 1 else ""
    return f"{place_text(move.source)}>{place_text(move.dest)}{count}"


def cards_text(cards):
    return "".join(map(card_name, cards))


def position_text(position):
    return " ".join([
        "/".join(map(cards_text, position.columns)),
        ",".join("-" if c is None else card_name(c) for c in position.cells),
        ",".join(map(str, position.foundations))])


def deals():
    rng = random.Random(1)
    numbers = [1, 2, 617, 32000, 32001, MAX_DEAL, *sorted(IMPOSSIBLE_DEALS)]
    numbers += [rng.randint(1, MAX_DEAL) for _ in range(150)]
    return [f"{n} {position_text(deal(n))}" for n in numbers]


def state(game):
    position = game.position
    safe = next_safe_move(position)
    return [
        f"position {position_text(position)}",
        "legal " + " ".join(sorted(map(move_text, position.legal_moves()))),
        f"safe {move_text(safe) if safe else '-'}",
        f"count {game.move_count} {cards_text(game.automatic_cards) or '-'}",
    ]


def games():
    """Aimless games, which get stuck, and solved ones, which reach the end."""
    lines = []
    for number in range(1, 25):
        rng = random.Random(number)
        auto = number % 2 == 0
        game = Game(deal(number))
        planned = {}
        if number > 14:
            position = deal(number)
            for move in solve(position).moves:
                planned[position] = move
                position = position.apply(move)
        lines += [f"game {number} {'auto' if auto else 'plain'}", *state(game)]
        for _ in range(130 if planned else 40):
            moves = game.position.legal_moves()
            if not planned and game.can_undo and rng.random() < 0.15:
                game.undo()
                lines.append("undo")
            elif not planned and game.can_redo and rng.random() < 0.5:
                game.redo()
                lines.append("redo")
            elif moves and not game.position.is_won():
                move = planned.get(game.position) or rng.choice(moves)
                game.play(move, auto)
                lines.append(f"play {move_text(move)}")
            else:
                break
            lines += state(game)
    return lines


def solutions():
    """Solver results: the start, the limit, the answer, positions searched, moves."""
    starts = [(deal(n), 500_000) for n in [*range(1, 21), 617, 781948]]
    starts.append((deal(11982), 500))
    for number in range(100, 120):  # from the middle of aimless games
        rng = random.Random(number)
        position = deal(number)
        for _ in range(12):
            moves = position.legal_moves()
            if moves:
                position = position.apply(rng.choice(moves))
        starts.append((position, 2000))
    lines = []
    for position, limit in starts:
        result = solve(position, max_positions=limit)
        lines += [f"start {position_text(position)}", f"limit {limit}",
                  f"answer {result.status.name} {result.positions}",
                  "moves " + " ".join(map(move_text, result.moves))]
    return lines


def write(folder=FOLDER):
    for name, lines in (("deals.txt", deals()), ("games.txt", games()),
                        ("solutions.txt", solutions())):
        (Path(folder) / name).write_text("\n".join(lines) + "\n")


if __name__ == "__main__":
    write(*sys.argv[1:])
