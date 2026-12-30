"""Solve numbered deals from the terminal."""

import argparse

from .cards import card_name
from .deals import MAX_DEAL, deal
from .solver import DEFAULT_MAX_POSITIONS, Status, solve


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(
        prog="freecell-solve", description="Solve a Microsoft FreeCell deal.")
    parser.add_argument("deal", type=int, help=f"deal number, 1 to {MAX_DEAL}")
    parser.add_argument("--max-positions", type=int, default=DEFAULT_MAX_POSITIONS)
    parser.add_argument("--max-seconds", type=float)
    args = parser.parse_args(argv)
    try:
        position = deal(args.deal)
        result = solve(position, max_positions=args.max_positions,
                       max_seconds=args.max_seconds)
    except ValueError as error:
        parser.error(str(error))

    print(f"Deal {args.deal}: {result.status.value} "
          f"({result.positions:,} positions, {result.seconds:.1f} s)")
    for number, move in enumerate(result.moves, 1):
        cards = (position.columns[move.source.index][-move.count:]
                 if move.source.kind == "column"
                 else (position.cells[move.source.index],))
        names = " ".join(map(card_name, cards))
        print(f"{number:4}. {names}: {_place(move.source)} to {_place(move.dest)}")
        position = position.apply(move)
    return 0 if result.status is Status.SOLVED else 1


def _place(place) -> str:
    if place.kind == "foundation":
        return "foundation"
    name = "free cell" if place.kind == "cell" else "column"
    return f"{name} {place.index + 1}"


if __name__ == "__main__":
    raise SystemExit(main())
