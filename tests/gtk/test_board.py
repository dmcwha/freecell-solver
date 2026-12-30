import time

from conftest import pump
from gi.repository import Gdk, Gtk

from freecell.cards import SPADES, parse_card
from freecell.deals import deal
from freecell.game import Game
from freecell.position import Move, cell, column
from freecell.session import Selection
from freecell_gtk.board import AUTOMATIC_GLIDE_MS, GLIDE_MS
from helpers import board as make_board


def middle(board, place, count=1):
    r = board.layout.rect(board.session.position, place, count)
    return r.x + r.width / 2, r.y + r.height / 8


def click(board, place, count=1):
    x, y = middle(board, place, count)
    board.drag_gesture.emit("drag-begin", x, y)
    board.drag_gesture.emit("drag-end", 0, 0)


def drag(board, start, end, count=1, drop=True):
    x, y = middle(board, start, count)
    to_x, to_y = middle(board, end)
    board.drag_gesture.emit("drag-begin", x, y)
    board.drag_gesture.emit("drag-update", to_x - x, to_y - y)
    if drop:
        board.drag_gesture.emit("drag-end", to_x - x, to_y - y)


def press(board, *names):
    for name in names:
        board.key_controller.emit("key-pressed", Gdk.keyval_from_name(name), 0,
                                  Gdk.ModifierType(0))


def use(window, position):
    window.board.session._game = Game(position)


def test_click_to_move(window):
    b = window.board
    click(b, column(0))
    assert b.session.selection == Selection(column(0), 1)
    click(b, cell(2))
    assert b.session.position.cells[2] == parse_card("6S")


def test_drag_a_run(window):
    use(window, make_board("KC 7H 6S", "8C"))
    drag(window.board, column(0), column(1), count=2)
    assert window.board.session.position == make_board("KC", "8C 7H 6S")


def test_drag_to_a_forbidden_place_changes_nothing(window):
    drag(window.board, column(0), column(1))
    assert window.board.session.position == deal(1)
    assert window.board.session.selection is None


def test_undo_during_a_drag_cancels_it(window):
    b = window.board
    click(b, column(0))
    click(b, cell(0))
    drag(b, column(1), cell(1), drop=False)
    window.activate_action("win.undo", None)
    b.drag_gesture.emit("drag-end", 200, -200)
    assert b.session.position == deal(1)


def test_double_click_sends_a_card_home(window):
    use(window, make_board("5H AS"))
    b = window.board
    x, y = middle(b, column(0))
    click(b, column(0))
    b.click_gesture.emit("pressed", 2, x, y)
    b.drag_gesture.emit("drag-begin", x, y)
    b.drag_gesture.emit("drag-end", 0, 0)
    assert b.session.position == make_board("5H", foundations=(0, 0, 0, 1))
    assert b.session.selection is None


def test_keyboard_play(window):
    b = window.board
    press(b, "Right", "Left", "space", "Up", "Return")
    assert b.session.position.cells[0] == parse_card("6S")
    assert b.cursor == Selection(cell(0), 1)


def test_keyboard_escape_and_home(window):
    use(window, make_board("AS"))
    b = window.board
    press(b, "Left", "Right", "space", "Escape")
    assert b.session.selection is None
    press(b, "f")
    assert b.session.position.foundations[SPADES] == 1


def test_cards_glide_to_their_new_place(window):
    Gtk.Settings.get_default().props.gtk_enable_animations = True
    b = window.board
    click(b, column(0))
    before = b.card_position(parse_card("6S"))
    click(b, cell(0))
    target = b.layout.rect(b.session.position, cell(0))
    assert b.card_position(parse_card("6S")) == before
    assert pump(lambda: b.card_position(parse_card("6S")) == (target.x, target.y), 3)


def test_every_card_draws(window):
    snapshot = Gtk.Snapshot()
    window.board.do_snapshot(snapshot)
    assert snapshot.to_node() is not None
    use(window, make_board(cells="KS", foundations=(13, 13, 13, 12)))
    window.board.do_snapshot(Gtk.Snapshot())


def is_home(board, card):
    rect = board.layout.rect(board.session.position, *board._home_of(card))
    return board.card_position(card) == (rect.x, rect.y)


def animate(on=True):
    Gtk.Settings.get_default().props.gtk_enable_animations = on


def test_automatic_cards_go_one_at_a_time_at_half_speed(window):
    use(window, make_board("5D 2S AS 9H", "5H AC"))
    animate()
    b = window.board
    cards = [parse_card(name) for name in ("9H", "AS", "2S", "AC")]
    starts = {card: b.card_position(card) for card in cards}
    started = time.monotonic()
    b.play(Move(column(0), cell(0)))
    assert set(b.session.automatic_cards) == set(cards[1:])
    order = [cards[0], *b.session.automatic_cards]

    def check():
        spots = [b.card_position(card) for card in order]
        landed = [is_home(b, card) for card in order]
        # Each card stays where it was until the one before it has landed.
        for i in range(1, len(order)):
            assert landed[i - 1] or spots[i] == starts[order[i]]
        b.do_snapshot(Gtk.Snapshot())
        return all(landed)

    assert pump(check, 5)
    expected = (GLIDE_MS + 3 * AUTOMATIC_GLIDE_MS) / 1000
    assert AUTOMATIC_GLIDE_MS == 2 * GLIDE_MS
    assert time.monotonic() - started >= expected * 0.9
    assert pump(lambda: not b.is_gliding, 1)


def test_waiting_cards_hurry_home_when_the_player_moves_on(window):
    use(window, make_board("5D 2S AS 9H", "5H AC", "KD"))
    animate()
    b = window.board
    b.play(Move(column(0), cell(0)))
    b.play(Move(column(2), cell(1)))
    started = time.monotonic()
    assert pump(lambda: not b.is_gliding, 3)
    assert time.monotonic() - started < AUTOMATIC_GLIDE_MS / 1000 * 2


def test_resizing_does_not_cut_a_glide_short(window):
    use(window, make_board("2S AS 9H"))
    animate()
    b = window.board
    b.play(Move(column(0), cell(0)))
    b.do_size_allocate(b.get_width() - 200, b.get_height() - 50, -1)
    assert not is_home(b, parse_card("AS"))
    assert pump(lambda: is_home(b, parse_card("AS")), 3)
