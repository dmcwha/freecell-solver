"""Draws cards as vector shapes, so they stay sharp at any size."""

from gi.repository import Gdk, Graphene, Gsk, Gtk, Pango

from freecell.cards import RANKS, is_red, rank, suit


def colour(text: str) -> Gdk.RGBA:
    rgba = Gdk.RGBA()
    rgba.parse(text)
    return rgba


RED = colour("#c01c28")
BLACK = colour("#241f31")
# Paper and court card panel, for the light and dark themes.
PAPER = {False: colour("#ffffff"), True: colour("#dedcd8")}
COURT = {False: colour("#f6f0dc"), True: colour("#cfc7ac")}
EDGE = colour("rgba(0,0,0,0.35)")
MARK = colour("rgba(255,255,255,0.28)")
CORNER = 0.07  # corner radius as a share of card width

# Suit shapes in a 100 x 100 box, in the order clubs, diamonds, hearts, spades.
SUIT_PATHS = [Gsk.Path.parse(text) for text in (
    "M29 25 A21 21 0 0 1 71 25 A21 21 0 0 1 29 25 Z "
    "M6 58 A21 21 0 0 1 48 58 A21 21 0 0 1 6 58 Z "
    "M52 58 A21 21 0 0 1 94 58 A21 21 0 0 1 52 58 Z "
    "M44 38 L56 38 C54 74 58 88 67 95 L33 95 C42 88 46 74 44 38 Z",
    "M50 3 L86 50 L50 97 L14 50 Z",
    "M50 94 C20 66 5 48 5 29 C5 14 16 6 28 6 C38 6 46 12 50 21 "
    "C54 12 62 6 72 6 C84 6 95 14 95 29 C95 48 80 66 50 94 Z",
    "M50 5 C75 30 95 44 95 61 C95 74 85 81 75 81 C66 81 58 77 54 70 "
    "C55 82 59 90 67 95 L33 95 C41 90 45 82 46 70 C42 77 34 81 25 81 "
    "C15 81 5 74 5 61 C5 44 25 30 50 5 Z",
)]


def rounded(x, y, width, height, radius) -> Gsk.RoundedRect:
    shape = Gsk.RoundedRect()
    shape.init_from_rect(Graphene.Rect().init(x, y, width, height), radius)
    return shape


def outline(snapshot, x, y, width, height, radius, thickness, rgba):
    snapshot.append_border(rounded(x, y, width, height, radius),
                           [thickness] * 4, [rgba] * 4)


def draw_suit(snapshot, which, x, y, size, rgba):
    snapshot.save()
    snapshot.translate(Graphene.Point().init(x, y))
    snapshot.scale(size / 100, size / 100)
    snapshot.append_fill(SUIT_PATHS[which], Gsk.FillRule.WINDING, rgba)
    snapshot.restore()


class CardArt:
    """Draws cards at one size, keeping each drawing to use again."""

    def __init__(self, widget: Gtk.Widget, width: float, height: float,
                 dark: bool):
        self.width = width
        self.height = height
        self._widget = widget
        self._dark = dark
        self._drawn: dict[int, Gsk.RenderNode] = {}

    def draw(self, snapshot, card: int, x: float, y: float):
        if card not in self._drawn:
            fresh = Gtk.Snapshot()
            self._draw_card(fresh, card)
            self._drawn[card] = fresh.to_node()
        snapshot.save()
        snapshot.translate(Graphene.Point().init(x, y))
        snapshot.append_node(self._drawn[card])
        snapshot.restore()

    def _draw_card(self, snapshot, card):
        w, h = self.width, self.height
        ink = RED if is_red(card) else BLACK
        shape = rounded(0, 0, w, h, w * CORNER)
        snapshot.push_rounded_clip(shape)
        snapshot.append_color(PAPER[self._dark], shape.bounds)
        if rank(card) > 10:
            panel = Graphene.Rect().init(w * 0.14, h * 0.32, w * 0.72, h * 0.6)
            snapshot.append_color(COURT[self._dark], panel)
        snapshot.pop()
        outline(snapshot, 0, 0, w, h, w * CORNER, max(1, w * 0.01), EDGE)

        # Rank and suit share the strip that shows when the card is covered.
        name = RANKS[rank(card) - 1].replace("T", "10")
        self._draw_text(snapshot, name, w * 0.08, h * 0.135, w * 0.31, ink)
        draw_suit(snapshot, suit(card), w * 0.67, h * 0.045, w * 0.25, ink)
        draw_suit(snapshot, suit(card), w * 0.25, h * 0.44, w * 0.5, ink)

    def _draw_text(self, snapshot, text, x, centre_y, size, rgba):
        layout = self._widget.create_pango_layout(text)
        font = Pango.FontDescription.from_string("Adwaita Sans, Cantarell, Sans Bold")
        font.set_absolute_size(size * Pango.SCALE)
        layout.set_font_description(font)
        snapshot.save()
        snapshot.translate(
            Graphene.Point().init(x, centre_y - layout.get_pixel_size().height / 2))
        snapshot.append_layout(layout, rgba)
        snapshot.restore()
