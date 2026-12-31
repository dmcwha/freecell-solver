"""Writes the upper half of each court card as a picture, as Android can't draw SVG files.

Phone cards have large corners of their own, with the picture beneath, so everything
else on the original cards is left out. Needs librsvg and cairo for Python. Run from
the project folder: python3 android/make_courts.py
"""

from pathlib import Path

import cairo
import gi

gi.require_version("Rsvg", "2.0")
from gi.repository import Rsvg  # noqa: E402

SOURCE = Path("src/freecell_gtk/decks")
TARGET = Path("android/app/src/main/res/drawable-nodpi")
WIDTH = 280  # about twice what a phone shows, so that it can be scaled down smoothly

# Card shape, then the left, top, right and bottom of the part to keep, as shares of
# the card's width. Fomin's starts to the right of the small corner numbers.
CROPS = {
    "kennard": (1.4, (0.155, 0.155, 0.845, 0.70)),
    "fomin": (1.5, (0.145, 0.083, 0.918, 0.75)),
}


def main():
    TARGET.mkdir(parents=True, exist_ok=True)
    for deck, (aspect, (left, top, right, bottom)) in CROPS.items():
        scale = WIDTH / (right - left)
        for rank in "JQK":
            for suit in "CDHS":
                surface = cairo.ImageSurface(
                    cairo.FORMAT_ARGB32, WIDTH, round((bottom - top) * scale))
                area = Rsvg.Rectangle()
                area.x, area.y = -left * scale, -top * scale
                area.width, area.height = scale, scale * aspect
                card = Rsvg.Handle.new_from_file(str(SOURCE / deck / f"{rank}{suit}.svg"))
                card.render_document(cairo.Context(surface), area)
                surface.write_to_png(str(TARGET / f"{deck}_{rank}{suit}.png".lower()))


if __name__ == "__main__":
    main()
