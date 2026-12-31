# FreeCell for Android: plan

A native Android version of the game in [PLAN.md](PLAN.md), for one phone: a Samsung
Galaxy S24 FE (6.7 inch, 1080 x 2340) running Android 17. Installed over USB, not from
a store. Only Android 17 and newer is supported.

## Decisions

- **Java**, with a custom view for the table. The rules, solver and saved-game logic
  are translated from Python. The GNOME interface is replaced.
- **Same repository**, under `android/`:

| Part | Purpose |
|---|---|
| `android/core/` | Rules, saved games and solver. Plain Java, no Android. |
| `android/speedtest/` | A small app that times the solver on the phone |
| `android/app/` | The Android app: touch, drawing and the screen |
| `android/make_courts.py` | Converts the court card pictures from SVG |
| `android/make_vectors.py` | Writes expected results from the Python version |

- **The Python version is the reference.** It writes files of deals, moves and results,
  and the Java version must match them exactly.
- **Tests are written before the code**, as for the desktop version.

## Phases

### 1. Rules (done)
Cards, Microsoft deals, legal moves, undo and redo, automatic moves, timer, and saving
a game in progress.

### 2. Solver (done)
- Wins deals 1-1000 and proves the eight impossible deals.
- Written, and gives the same answers and moves as the Python solver. On the desktop with a
  256 MB limit, deals 1-6000 took 1 ms each at the median and 2 seconds at worst. Only deal
  2172 reached the 500,000-position limit.
- **Decision: build on it.** Two runs on the phone over deals 1-1000 and the four hardest of
  1-6000 took 1 ms at the median, 70 ms or less for 99%, and 1.8 seconds at worst.
- Memory peaked at 199 of the 256 MB allowed, including garbage not yet collected. So the
  game must run only one search at a time, and treat running out of memory as giving up.

### 3. Playable game (done)
- Readability was the biggest risk, as eight columns upright leave each card about 8 mm
  wide. An early table with large corner numbers was tried on the phone first.
- Tap cards to select them, then tap where they go, or drag them. Double tap a card to send
  it to its foundation. Cards that can't move shake.
- New, Undo and Redo at the bottom, within thumb reach. Both orientations. Animations.
- Safe cards go home by themselves, one at a time, and count as moves.
- Saved after every move, as Android can close the app at any time.

### 4. Everything else (written, to be tried on the phone)
- Hints, solution playback, dead-end warnings, statistics, preferences, dark mode and
  TalkBack, all working as on the desktop. A menu holds what doesn't fit on the buttons.
- Leaving a game asks first, instead of offering a way back afterwards.
- The Kennard and Fomin sets keep the large corners, and use the upper half of each court
  picture beneath them. Whole cards would have corner numbers about 1 mm tall.

### 5. Release
App icon, and signing with a key that is kept out of the repository and backed up.
Losing the key would mean uninstalling the app, and losing statistics, to update it.

## Installing on the phone

Once: tap Settings > About phone > Software information > Build number seven times, then
turn on Settings > Developer options > USB debugging. If that is blocked, turn off
Settings > Security and privacy > Auto Blocker until finished.

Then, from a normal Fedora terminal with the phone plugged in:

    sudo dnf install android-tools
    adb devices                    # and tap Allow on the phone
    adb install -r freecell.apk    # -r updates it, keeping saved data

## Building and testing

Needs a Java 21 development kit and Gradle 9. From `android/`:

    gradle :core:test

The apps also need Google's Android tools: platform 37.0 and build tools 37.0.0. Set
`ANDROID_HOME` to their folder, or they are left out of the build:

    gradle :app:assembleRelease :speedtest:assembleRelease

After changing the rules in the Python version, write the expected results again from
the project folder, and make the Java version match:

    PYTHONPATH=src python3 android/make_vectors.py
