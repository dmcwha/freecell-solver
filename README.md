# FreeCell

A FreeCell card game for the GNOME desktop that can also solve the game for you. Ask
for a hint, watch a full solution play out, or find out that a position can't be won.

![A game in progress, with a hint outlining the king of spades and the empty column it should move to](docs/screenshot.png)

## Features

- **Hints and solutions** from any position, not just the opening deal. Pause a
  solution, step through it, or take over at any point.
- **Dead-end warnings**, if you want them, when a position is proven unwinnable.
- **Numbered deals** from 1 to 1,000,000, matching Microsoft FreeCell. New games skip
  the eight known to be impossible.
- **Mouse or keyboard:** drag cards, click them, or play entirely from the keyboard.
- **Automatic moves** for cards that can't be needed again. You can turn this off.
- **Three card designs**, and light and dark themes.
- **Unlimited undo**, statistics, and a saved game that carries on where you left off.

## Install

You need Python 3.12, GTK 4 and libadwaita 1.8, or newer versions of them. On Fedora:

```sh
sudo dnf install git python3-gobject gtk4 libadwaita librsvg2
git clone https://github.com/dmcwha/freecell-solver.git
cd freecell-solver
./install.sh
```

FreeCell then appears in your app list. It is installed for your user only, so the
script doesn't need `sudo`.

- **Update:** run `git pull`, then `./install.sh` again.
- **Remove:** run `./install.sh --uninstall`. Your saved game, statistics and
  preferences are kept in `~/.local/share/freecell-solver`.

It was written for Fedora. Other distributions should work if they have recent enough
versions of the packages above, but the package names will differ.

## Android

There is also an Android version, written in Java for one phone. It needs Android 17 or
newer and isn't in any app store, so you have to build it and install it over USB.
[ANDROID_PLAN.md](ANDROID_PLAN.md) explains how.

- Tap cards to select them, then tap where they go, or drag them.
- Double tap a card to send it to its foundation.
- Hints, solutions, statistics and preferences work as they do on the desktop.

## Keyboard shortcuts

| Keys | Action |
|---|---|
| Arrow keys | Move around the table; Up also takes in more of a run of cards |
| Space or Enter | Pick up cards, or place them |
| F | Send a card to its foundation |
| Escape | Clear the selection |
| Ctrl+Z, Ctrl+Shift+Z | Undo, redo |
| Ctrl+H | Hint |
| Ctrl+S | Show the solution |
| Ctrl+P | Pause or continue the solution |
| Ctrl+N, Ctrl+G, Ctrl+R | New game, choose a deal, restart the deal |

With the mouse, double-click a card to send it to its foundation.

## The solver

The solver is plain Python and uses a best-first search. It solves every deal from 1 to
1,000, typically in a few hundredths of a second and at worst in a few seconds on a 2018
laptop processor. It also proves the eight impossible deals unwinnable. Solutions
aren't the shortest possible.

It works without GTK, so you can use it from a terminal:

```sh
PYTHONPATH=src python3 -m freecell.cli 617
```

## Development

```sh
python3 -m venv --system-site-packages .venv
.venv/bin/pip install -e '.[dev]'
.venv/bin/pytest              # quick tests
.venv/bin/pytest -m slow      # solves 1,000 deals; takes a minute or two
PYTHONPATH=src python3 -m freecell_gtk   # run without installing
```

The window tests need a display and briefly open windows. They are left out, with a
note, if GTK isn't available. The game logic and solver are in `src/freecell`, the
GNOME app is in `src/freecell_gtk`, and the design is described in [PLAN.md](PLAN.md).

## Licence

Copyright © 2026 David McWha. The code is free software under the
[GNU General Public License](LICENSE), version 3 or later.

The two sets of card pictures are in the public domain
([CC0](https://creativecommons.org/publicdomain/zero/1.0/)), by
[Adrian Kennard](https://www.me.uk/cards/) and
[Dmitry Fomin](https://commons.wikimedia.org/wiki/Category:SVG_English_pattern_playing_cards).
See [the notes on their sources](src/freecell_gtk/decks/README.md).
