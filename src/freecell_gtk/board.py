"""The card table: draws a session and turns mouse and keyboard input into moves."""

import logging

from gi.repository import Adw, Gdk, GLib, GObject, Graphene, Gtk

from freecell.cards import make_card
from freecell.decks import DECKS
from freecell.layout import Layout
from freecell.position import Move, Place, column, foundation
from freecell.session import COLUMN_ROW, TOP_ROW, Selection, Session, move_cursor
from freecell.speech import describe, describe_move

from .card_art import (
    CORNER, MARK, CardArt, PictureArt, PicturesMissing, colour, draw_suit, outline,
)

log = logging.getLogger(__name__)

TABLE = {False: colour("#26654b"), True: colour("#173d2e")}  # keyed by dark theme
SELECTED = colour("#f8e45c")
CURSOR = colour("#99c1f1")
HINT = colour("#ff7800")
GLIDE_MS = 160
AUTOMATIC_GLIDE_MS = 320  # slower, as the player isn't expecting these
SHARPEN_AFTER_MS = 120  # once the window stops changing size
DRAG_THRESHOLD = 6  # pixels the pointer moves before a click becomes a drag

_DIRECTIONS = {
    Gdk.KEY_Left: "left", Gdk.KEY_KP_Left: "left",
    Gdk.KEY_Right: "right", Gdk.KEY_KP_Right: "right",
    Gdk.KEY_Up: "up", Gdk.KEY_KP_Up: "up",
    Gdk.KEY_Down: "down", Gdk.KEY_KP_Down: "down",
}
_CONFIRM = {Gdk.KEY_space, Gdk.KEY_Return, Gdk.KEY_KP_Enter}


class Board(Gtk.Widget):
    __gtype_name__ = "FreecellBoard"
    __gsignals__ = {
        "changed": (GObject.SignalFlags.RUN_LAST, None, ()),
        # The player has used the mouse or keyboard on the table.
        "touched": (GObject.SignalFlags.RUN_LAST, None, ()),
        # Every card has reached its place after a change.
        "settled": (GObject.SignalFlags.RUN_LAST, None, ()),
    }

    def __init__(self, session: Session, deck: str = "basic"):
        # As an application, the table gets its keys even with a screen reader on.
        super().__init__(focusable=True, hexpand=True, vexpand=True,
                         accessible_role=Gtk.AccessibleRole.APPLICATION)
        self.last_spoken = ""
        self.update_property([Gtk.AccessibleProperty.LABEL], ["FreeCell table"])
        self.session = session
        self.layout = Layout(0, 0)
        self.cursor = Selection(column(0), 1)
        self.hint: Move | None = None
        self._cursor_shown = False
        self._deck = deck
        self._art: CardArt | PictureArt | None = None
        self._sharpen_timer = 0
        self._style = Adw.StyleManager.get_default()
        self._style_watch = self._style.connect("notify::dark", self._on_dark)

        self._grabbed: Selection | None = None  # pressed, and may become a drag
        self._pressed_at: tuple[Place, int] | None = None
        self._offset: tuple[float, float] | None = None  # set once dragging
        self._after_double_click = False

        self._glide_from: dict[int, tuple[float, float]] = {}
        self._glide_delay: dict[int, int] = {}  # when each sets off, in ms
        self._glide_ms = 0.0  # how long the cards have been gliding
        self._glide = Adw.TimedAnimation.new(
            self, 0, GLIDE_MS, GLIDE_MS,
            Adw.CallbackAnimationTarget.new(self._on_glide))
        self._glide.set_easing(Adw.Easing.LINEAR)  # each card is eased separately

        self.click_gesture = Gtk.GestureClick()
        self.click_gesture.connect("pressed", self._on_pressed)
        self.add_controller(self.click_gesture)
        self.drag_gesture = Gtk.GestureDrag()
        self.drag_gesture.connect("drag-begin", self._on_drag_begin)
        self.drag_gesture.connect("drag-update", self._on_drag_update)
        self.drag_gesture.connect("drag-end", self._on_drag_end)
        self.drag_gesture.connect("cancel", self._on_drag_cancel)
        self.add_controller(self.drag_gesture)
        self.drag_gesture.group(self.click_gesture)
        self.key_controller = Gtk.EventControllerKey()
        self.key_controller.connect("key-pressed", self._on_key)
        self.add_controller(self.key_controller)

    # --- changing the game ---

    def show_session(self, session: Session):
        def switch():
            self.session = session
        self._change(switch)
        self.say(f"Deal {session.deal_number}")

    def play(self, move: Move):
        self._change_aloud(lambda: self.session.play(move))

    def click(self, place: Place, count: int = 1) -> bool:
        return self._change_aloud(lambda: self.session.click(place, count))

    def send_home(self, place: Place) -> bool:
        return self._change_aloud(lambda: self.session.send_home(place))

    def show_hint(self, move: Move | None):
        self.hint = move
        self.queue_draw()
        if move is not None:
            self.say(f"Hint: {describe_move(self.session.position, move)}")

    def undo(self):
        self._change(self.session.undo)
        self.say("Undone")

    def redo(self):
        self._change(self.session.redo)
        self.say("Redone")

    def say(self, text: str):
        """Have a screen reader, if there is one, say something."""
        self.last_spoken = text
        self.announce(text, Gtk.AccessibleAnnouncementPriority.MEDIUM)

    def close(self):
        """Stop following the theme. Call when finished with the table."""
        self._style.disconnect(self._style_watch)
        self._cancel_sharpen()

    def _change_aloud(self, action):
        """Make a change and say what moved or was selected."""
        before, selected = self.session.position, self.session.selection
        result = self._change(action)
        if self.session.position != before:
            text = describe_move(before, self.session.last_move)
            automatic = len(self.session.automatic_cards)
            if automatic:
                text += (f", then {automatic} card{'s' if automatic > 1 else ''} "
                         "to foundations")
            self.say(text)
        elif self.session.selection is not None:
            self.say(f"Selected {describe(before, self.session.selection)}")
        elif selected is not None:
            self.say("Nothing selected")
        return result

    def _change(self, action):
        """Do something to the game, then glide cards from where they were.

        Cards the player moved go first, all together. Automatic ones follow, one
        at a time. Any still on their way from an earlier change hurry home.
        """
        before = {card: self.card_position(card) for card in range(52)}
        self._forget_drag()
        self.hint = None
        result = action()
        self._glide_from = {}
        moved = {card: spot for card, spot in before.items()
                 if spot is not None and spot != self.card_position(card)}
        gliding = bool(moved) and self.get_width() > 0
        if gliding:
            self._glide_from = moved
            self._glide_ms = 0.0
            automatic = [c for c in self.session.automatic_cards if c in moved]
            total = GLIDE_MS if len(moved) > len(automatic) else 0
            self._glide_delay = {}
            for card in automatic:
                self._glide_delay[card] = total
                total += AUTOMATIC_GLIDE_MS
            self._glide.reset()
            self._glide.set_duration(total)
            self._glide.set_value_to(total)
        self.queue_draw()
        self.emit("changed")
        if gliding:
            self._glide.play()
        else:
            self.emit("settled")
        return result

    @property
    def is_gliding(self) -> bool:
        return bool(self._glide_from)

    def _glide_share(self, card) -> float:
        """How much of its glide a card has done: 0 while waiting, 1 once there."""
        if card not in self._glide_from:
            return 1
        if card in self._glide_delay:
            share = (self._glide_ms - self._glide_delay[card]) / AUTOMATIC_GLIDE_MS
        else:
            share = self._glide_ms / GLIDE_MS
        return min(1, max(0, share))

    def _on_glide(self, value):
        self._glide_ms = value
        if value >= self._glide.get_value_to():
            self._glide_from = {}
            self.emit("settled")
        self.queue_draw()

    # --- where cards are ---

    def _home_of(self, card) -> Selection | None:
        """The place a card is resting, not counting any drag or glide."""
        position = self.session.position
        if card in position.cells:
            return Selection(TOP_ROW[position.cells.index(card)], 1)
        for i, cards in enumerate(position.columns):
            if card in cards:
                return Selection(column(i), len(cards) - cards.index(card))
        if card // 4 < position.foundations[card % 4]:
            return Selection(foundation(card % 4), 1)
        return None

    def card_position(self, card) -> tuple[float, float] | None:
        """The top left corner of a card as it is drawn right now."""
        home = self._home_of(card)
        if home is None:
            return None
        rect = self.layout.rect(self.session.position, *home)
        x, y = rect.x, rect.y
        if self._is_dragged(home):
            return x + self._offset[0], y + self._offset[1]
        share = self._glide_share(card)
        if share < 1:
            start = self._glide_from[card]
            eased = Adw.Easing.ease(Adw.Easing.EASE_OUT_CUBIC, share)
            x = start[0] + (x - start[0]) * eased
            y = start[1] + (y - start[1]) * eased
        return x, y

    def _is_dragged(self, home) -> bool:
        return (self._offset is not None and home.place == self._grabbed.place
                and home.count <= self._grabbed.count)

    # --- mouse and touch ---

    def _on_pressed(self, _gesture, presses, x, y):
        hit = self.layout.hit(self.session.position, x, y)
        if presses == 2 and hit is not None and hit[1] == 1:
            self._after_double_click = self.send_home(hit[0])

    def _on_drag_begin(self, _gesture, x, y):
        self.emit("touched")
        self.grab_focus()
        self._cursor_shown = False
        self._forget_drag()
        self._pressed_at = self.layout.hit(self.session.position, x, y)
        if self._pressed_at is not None:
            if self.session.position.cards_to_move(*self._pressed_at) is not None:
                self._grabbed = Selection(*self._pressed_at)

    def _on_drag_update(self, _gesture, dx, dy):
        if self._grabbed is None:
            return
        if self._offset is None and max(abs(dx), abs(dy)) < DRAG_THRESHOLD:
            return
        if self._offset is None:
            self.session.selection = None
        self._offset = (dx, dy)
        self.queue_draw()

    def _on_drag_end(self, gesture, dx, dy):
        if self._after_double_click:
            self._after_double_click = False
            self._forget_drag()
        elif self._offset is not None:
            self._on_drag_update(gesture, dx, dy)
            target = self._drop_target()
            if target is not None:
                self.play(Move(self._grabbed.place, target, self._grabbed.count))
            else:
                self._change(lambda: None)  # glide back
        elif self._pressed_at is not None:
            self.click(*self._pressed_at)
        elif self.session.selection is not None:
            self.session.selection = None
            self.queue_draw()
        self._pressed_at = None

    def _on_drag_cancel(self, _gesture, _sequence):
        if self._offset is not None:
            self._change(lambda: None)
        self._forget_drag()

    def _forget_drag(self):
        self._grabbed = self._offset = self._pressed_at = None

    def _drop_target(self) -> Place | None:
        rect = self.layout.rect(self.session.position, *self._grabbed)
        return self.layout.drop(
            self.session.position, rect.x + self._offset[0], rect.y + self._offset[1],
            self.session.targets(*self._grabbed))

    # --- keyboard ---

    def _on_key(self, _controller, key, _code, state):
        if state & (Gdk.ModifierType.CONTROL_MASK | Gdk.ModifierType.ALT_MASK):
            return False
        position = self.session.position
        if position.cards_to_move(*self.cursor) is None:
            self.cursor = Selection(self.cursor.place, 1)  # the cards have changed
        if key in _DIRECTIONS:
            self.cursor = move_cursor(position, self.cursor, _DIRECTIONS[key])
            self.say(describe(position, self.cursor))
        elif key in _CONFIRM:
            if self.click(*self.cursor):
                self.cursor = Selection(self.cursor.place, 1)
        elif key in (Gdk.KEY_f, Gdk.KEY_F):
            self.send_home(self.cursor.place)
        elif key == Gdk.KEY_Escape:
            if self._offset is not None:
                self._change(lambda: None)
            self.session.selection = None
        else:
            return False
        self.emit("touched")
        self._cursor_shown = True
        self.queue_draw()
        return True

    # --- drawing ---

    def do_measure(self, orientation, _for_size):
        if orientation == Gtk.Orientation.HORIZONTAL:
            return 340, 900, -1, -1
        return 300, 640, -1, -1

    def do_size_allocate(self, width, height, _baseline):
        if (width, height) != (self.layout.width, self.layout.height):
            self._lay_out(width, height)

    def show_deck(self, deck: str):
        self._deck = deck
        self._art = None
        self._lay_out(self.layout.width, self.layout.height)
        self.queue_draw()

    def _lay_out(self, width, height):
        old, self.layout = self.layout, Layout(width, height, DECKS[self._deck].aspect)
        self._new_art()
        if self._glide_from:
            # Keep cards on their way, from the matching point on the new layout.
            before = old.rect(self.session.position, TOP_ROW[0])
            after = self.layout.rect(self.session.position, TOP_ROW[0])
            scale = after.width / before.width
            self._glide_from = {
                card: (after.x + (x - before.x) * scale, after.y + (y - before.y) * scale)
                for card, (x, y) in self._glide_from.items()}

    def _new_art(self):
        size = self.layout.card_width, self.layout.card_height
        dark = self._style.get_dark()
        if self._art is None and DECKS[self._deck].has_pictures:
            try:
                self._art = PictureArt(self._deck)
            except PicturesMissing as error:
                log.warning("using basic cards, as the pictures won't load: %s", error)
        if isinstance(self._art, PictureArt):
            self._art.resize(*size, dark)
        else:
            self._art = CardArt(self, *size, dark)

    def _scale(self) -> float:
        """Screen pixels per unit, which needn't be a whole number."""
        native = self.get_native()
        surface = native.get_surface() if native is not None else None
        return surface.get_scale() if surface is not None else self.get_scale_factor()

    def _place_in_window(self) -> tuple[float, float]:
        native = self.get_native()
        if native is None:
            return 0, 0
        found, corner = self.compute_point(native, Graphene.Point().init(0, 0))
        left, top = native.get_surface_transform()
        return (corner.x + left, corner.y + top) if found else (0, 0)

    def _sharpen_soon(self):
        self._cancel_sharpen()
        self._sharpen_timer = GLib.timeout_add(SHARPEN_AFTER_MS, self._sharpen)

    def _sharpen(self):
        self._sharpen_timer = 0
        if isinstance(self._art, PictureArt):
            self._art.sharpen()
            self.queue_draw()
        return GLib.SOURCE_REMOVE

    def _cancel_sharpen(self):
        if self._sharpen_timer:
            GLib.source_remove(self._sharpen_timer)
            self._sharpen_timer = 0

    def _on_dark(self, *_):
        self._new_art()
        self.queue_draw()

    def do_snapshot(self, snapshot):
        position = self.session.position
        self._art.aim(self._scale(), *self._place_in_window())
        if not self._art.is_sharp:
            self._sharpen_soon()
        snapshot.append_color(
            TABLE[self._style.get_dark()],
            Graphene.Rect().init(0, 0, self.get_width(), self.get_height()))
        for place in TOP_ROW + COLUMN_ROW:
            self._draw_place(snapshot, place)

        resting = []
        for s, top in enumerate(position.foundations):
            # Cards still arriving show, and so does the one they will cover.
            arriving = [r for r in range(1, top + 1)
                        if make_card(r, s) in self._glide_from]
            for r in range(max(1, min([top, *arriving]) - 1), top + 1):
                resting.append(make_card(r, s))
        resting += [card for card in position.cells if card is not None]
        resting += [card for cards in position.columns for card in cards]
        lifted = [card for card in resting if self._is_dragged(self._home_of(card))]
        waiting, moving, still = [], [], []
        for card in resting:
            if card not in lifted:
                share = self._glide_share(card)
                group = still if share == 1 else moving if share > 0 else waiting
                group.append(card)
        # Of cards waiting in one column, the next to go is on top.
        waiting.sort(key=lambda card: -self._glide_delay.get(card, 0))
        for card in still + waiting:
            self._art.draw(snapshot, card, *self.card_position(card))
        self._draw_marks(snapshot)
        for card in moving + lifted:
            self._art.draw(snapshot, card, *self.card_position(card))

    def _draw_place(self, snapshot, place):
        x, y, w, h = self.layout.rect(self.session.position, place, 1)
        if place.kind == "column":
            if self.session.position.columns[place.index]:
                return
        outline(snapshot, x, y, w, h, w * CORNER, max(1, w * 0.02), MARK)
        if place.kind == "foundation":
            draw_suit(snapshot, place.index, x + w * 0.27, y + h / 2 - w * 0.23,
                      w * 0.46, MARK)

    def _draw_marks(self, snapshot):
        if self.hint is not None:
            source, dest, count = self.hint
            self._draw_mark(snapshot, Selection(source, count), HINT)
            self._draw_mark(snapshot, Selection(dest, 1), HINT)
        if self.session.selection is not None:
            self._draw_mark(snapshot, self.session.selection, SELECTED)
        if self._offset is not None:
            target = self._drop_target()
            if target is not None:
                self._draw_mark(snapshot, Selection(target, 1), SELECTED)
        if self._cursor_shown and self.has_focus():
            self._draw_mark(snapshot, self.cursor, CURSOR, inset=True)

    def _draw_mark(self, snapshot, cards, rgba, inset=False):
        """Outline the last cards.count cards at a place."""
        first = self.layout.rect(self.session.position, *cards)
        last = self.layout.rect(self.session.position, cards.place, 1)
        thick = max(2, first.width * 0.045)
        out = 0 if inset else thick / 2
        outline(snapshot, first.x - out, first.y - out, first.width + 2 * out,
                last.y + last.height - first.y + 2 * out, first.width * CORNER + out,
                thick, rgba)
