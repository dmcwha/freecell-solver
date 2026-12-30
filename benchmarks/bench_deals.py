"""Time the solver on many deals: bench_deals.py [first] [last] [--workers N] ...

Solutions are checked by the tests, not here. Any solver weight can be changed
for one run, e.g. --set HELD=4 --set STEP=0.
"""

import argparse
import multiprocessing
import statistics
import time

from freecell import solver
from freecell.deals import deal


def set_weights(weights):
    for name, value in weights:
        if not hasattr(solver, name):
            raise SystemExit(f"no such weight: {name}")
        setattr(solver, name, float(value))


def run(job):
    number, limit = job
    r = solver.solve(deal(number), max_positions=limit)
    return number, r.status, r.positions, r.seconds, len(r.moves)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("first", type=int, nargs="?", default=1)
    parser.add_argument("last", type=int, nargs="?", default=1000)
    parser.add_argument("--workers", type=int, default=4)
    parser.add_argument("--max-positions", type=int, default=solver.DEFAULT_MAX_POSITIONS)
    parser.add_argument("--set", action="append", default=[],
                        type=lambda text: text.split("="))
    args = parser.parse_args()

    began = time.monotonic()
    jobs = [(n, args.max_positions) for n in range(args.first, args.last + 1)]
    with multiprocessing.Pool(args.workers, set_weights, (args.set,)) as pool:
        rows = list(pool.imap_unordered(run, jobs))

    solved = [r for r in rows if r[1] is solver.Status.SOLVED]
    print(f"{len(solved)}/{len(rows)} solved in {time.monotonic() - began:.0f} s "
          f"with {args.workers} workers {args.set or ''}")
    for label, values in [("seconds", [r[3] for r in rows]),
                          ("positions", [r[2] for r in rows]),
                          ("moves", [r[4] for r in solved])]:
        values.sort()
        at = lambda share: values[min(len(values) - 1, int(share * len(values)))]
        print(f"  {label:9} median {statistics.median(values):9.2f}  "
              f"90% {at(.9):9.2f}  99% {at(.99):9.2f}  max {values[-1]:9.2f}")
    print("  within 1 s:", sum(r[3] <= 1 for r in solved))
    print("  not solved:", sorted(r[0] for r in rows if r not in solved))
    print("  slowest:", [(r[0], round(r[3], 1))
                         for r in sorted(rows, key=lambda r: -r[3])[:5]])


if __name__ == "__main__":
    main()
