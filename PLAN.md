# FreeCell for GNOME: plan

A FreeCell game for the GNOME desktop that can also solve deals and show the
solution. Python, GTK4 and libadwaita. Tests are written before the code.

## Structure

| Part | Purpose |
|---|---|
| `src/freecell/` | Rules, deals, undo and solver. Must never import GTK. |
| Command-line tool | Solves deals from the terminal, for testing and benchmarks |
| GNOME app | The playable game |

## Phases

### 1. Game rules
- Cards, board, legal moves, win detection, undo/redo.
- Multi-card moves limited by free cells and empty columns.
- Microsoft deal numbering (1 to 1,000,000).
- Cards cannot be moved back off the foundations, as in Microsoft FreeCell.

### 2. Solver
- Weighted best-first search from any position, not only opening deals.
- Treat positions differing only in column or free cell order as the same.
- Automatically play cards that are always safe to move up.
- Results: solved, proven unsolvable, or gave up (time, position or memory limit).
- Runs in a separate process so it can be cancelled without freezing the game.
- Every solution is replayed through the phase 1 rules.
- **Decision point, settled:** plain Python is fast enough, so no C or Java.
  Deals 1-1000 on an i5-8259U: all solved, median 0.02 s, 993 within 1 s,
  slowest 4.3 s. Median solution is 97 moves (not the shortest possible).
- Memory: about 172 bytes per position, so about 90 MB at the default limit of
  500,000 positions.
- Proves all 8 known unsolvable deals up to 1,000,000 unsolvable, each in
  seconds. This makes the dead-end notice in phase 4 practical.

### 3. Playable game
- Custom GTK widget with scalable SVG cards.
- Drag and drop, click to move, double-click to foundation, keyboard play.
- New game, choose deal number, restart, undo/redo, timer, animations.

### 4. Solutions in the game
- Hint: highlight the next good move.
- Show solution: play, pause, step, speed; take over at any point.
- Optional dead-end notice.

### 5. Polish and packaging
- Statistics, saved games, dark mode, preferences, accessibility labels.
- Flatpak, desktop entry and icon. Keep Flathub possible: settle the app ID,
  licence and card artwork rights before publishing.

## Testing
- pytest, plus Hypothesis for rules that must hold in every position.
- Write a failing test, confirm why it fails, write the code, tidy up.
- Quick tests run after every change. Long ones are marked `slow`.
- Speed benchmarks are separate from the tests, since timings vary.
- Game logic (selection, hints, playback, timer) stays outside GTK so it can be
  tested without a window. Appearance and feel are checked by hand.

## Commands
    python3 -m venv .venv
    .venv/bin/pip install -e '.[dev]'
    .venv/bin/pytest              # quick tests
    .venv/bin/pytest -m slow      # slow tests
    .venv/bin/freecell-solve 617  # solve one deal
    .venv/bin/python benchmarks/bench_deals.py 1 1000
