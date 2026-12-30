# FreeCell for GNOME: plan

A FreeCell game for the GNOME desktop that can also solve deals and show the
solution. Python, GTK4 and libadwaita. Tests are written before the code.

## Structure

| Part | Purpose |
|---|---|
| `src/freecell/` | Rules, deals, undo and solver. Must never import GTK. |
| Command-line tool | Solves deals from the terminal, for testing and benchmarks |
| `src/freecell_gtk/` | The GNOME app: window, card table and drawing |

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
- Custom GTK widget, with cards that are sharp at any size.
- Drag and drop, click to move, double-click to foundation, keyboard play.
- New game (never one of the 8 impossible deals), choose deal number, restart,
  undo/redo, timer, animations.
- Leaving a game in progress offers a "Go Back" button for a few seconds.
- The timer starts with the first move and pauses while the window is inactive.

### 4. Solutions in the game
- Hint: outlines the cards to move and where they go.
- Show solution: play, pause, step and three speeds. Touching the table pauses
  it, and making a move of your own takes over.
- Dead-end notice: a banner when the position is proven unwinnable. Off unless
  switched on in the menu, since it gives something away.
- Safe cards go to the foundations by themselves after each move, one at a
  time and at half the usual speed. Each adds to the move count, and one undo takes back the move
  and the cards that followed it. On unless switched off in the menu.
- The solver runs in its own process. Solutions and dead ends already found are
  remembered, so following a solution never solves twice.

### 5. Polish and packaging

In the game (done):
- The game in progress is saved after every move and carries on at the next start.
- Statistics. Leaving a game that was played counts as a loss, unless "Go Back" is
  used. Restarting the same deal doesn't, and games the solution played in are left
  out altogether.
- Three card designs: basic (drawn in code), Kennard and Fomin. The last two are
  public domain pictures, credited in `src/freecell_gtk/decks/README.md`. Drawing
  them needs librsvg; without it the basic cards are used.
- Preferences: safe cards, dead ends, cards, and a light, dark or system theme. The
  solution speed and window size are remembered too.
- Screen readers are told about moves, selections, hints and dead ends.
- Files are in `~/.local/share/freecell-solver`. A damaged one is set aside as
  `.damaged` and the game starts without it.

Packaging (done):
- `install.sh` installs for one user, without `sudo`, and adds an icon and an app
  list entry. Run it again to update, or with `--uninstall` to remove everything but
  the saved game, statistics and preferences.
- Licence: GPL-3.0-or-later. The card pictures are CC0.
- A Flatpak isn't needed for personal use. It could be added later, reusing the icon
  and app list entry in `data/`.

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

## Running the game
On Fedora, in a normal terminal (not one inside a Flatpak editor):

    sudo dnf install python3-gobject gtk4 libadwaita librsvg2
    ./install.sh

Or, to run it from this folder without installing:

    PYTHONPATH=src python3 -m freecell_gtk

The window tests in `tests/gtk` need the same packages and a display. They are
left out, with a note, where those are missing. Needs libadwaita 1.8 or newer.
