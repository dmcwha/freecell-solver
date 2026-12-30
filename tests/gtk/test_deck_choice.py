import pytest
from conftest import pump
from gi.repository import Gdk, Graphene, Gtk

from freecell.cards import parse_card
from freecell.decks import DECKS
from freecell_gtk import card_art
from test_window import act


def draw(board):
    snapshot = Gtk.Snapshot()
    board.do_snapshot(snapshot)
    return snapshot.to_node()


@pytest.mark.parametrize("name", ["kennard", "fomin"])
def test_choosing_pictures_in_preferences(window, name):
    act(window, "preferences")
    dialog = window.get_visible_dialog()
    assert dialog.deck.get_selected() == 0
    dialog.deck.set_selected(list(DECKS).index(name))
    assert window.settings.deck == name
    assert draw(window.board) is not None
    pictures = window.board._art.pictures
    assert len(pictures) == 52
    layout = window.board.layout
    assert layout.card_height / layout.card_width == pytest.approx(DECKS[name].aspect)
    dialog.deck.set_selected(0)
    assert window.settings.deck == "basic"
    assert isinstance(window.board._art, card_art.CardArt)
    draw(window.board)


def test_the_choice_is_remembered(open_window):
    first = open_window(deal_number=1)
    first.set_deck("fomin")
    first.close()
    second = open_window()
    assert second.settings.deck == "fomin"
    assert isinstance(second.board._art, card_art.PictureArt)


def test_pictures_are_redrawn_sharp_after_resizing(window):
    b = window.board
    window.set_deck("kennard")
    draw(b)
    b.do_size_allocate(1500, 1100, -1)
    wanted = round(b.layout.card_width * b._scale())
    draw(b)  # stretched at first, so that resizing stays smooth
    assert pump(lambda: all(p.get_width() == wanted for p in b._art.pictures.values()), 5)


def test_basic_cards_are_used_if_the_pictures_are_missing(window, monkeypatch, tmp_path):
    monkeypatch.setattr(card_art, "DECK_FOLDER", tmp_path)
    window.set_deck("kennard")
    assert isinstance(window.board._art, card_art.CardArt)
    draw(window.board)


def pixels(texture):
    data, stride = download(texture)
    assert stride == texture.get_width() * 4
    return data


def download(texture):
    loader = Gdk.TextureDownloader.new(texture)
    loader.set_format(Gdk.MemoryFormat.B8G8R8A8_PREMULTIPLIED)
    data, stride = loader.download_bytes()
    return data.get_data(), stride


@pytest.mark.parametrize("scale", [1, 1.5, 2])
@pytest.mark.parametrize("name", ["kennard", "fomin"])
def test_pictures_reach_the_screen_unblurred(window, name, scale):
    """What is drawn must be the picture itself, pixel for pixel."""
    art = card_art.PictureArt(name)
    art.resize(98, 98 * DECKS[name].aspect, False)
    art.aim(scale, 0, 0)
    snapshot = Gtk.Snapshot()
    snapshot.scale(scale, scale)
    king = parse_card("KS")
    art.draw(snapshot, king, 20.3, 31.7)
    picture = art.pictures[king]
    screen = window.get_renderer().render_texture(
        snapshot.to_node(), Graphene.Rect().init(
            round(20.3 * scale), round(31.7 * scale),
            picture.get_width(), picture.get_height()))
    wrong = [abs(a - b) for a, b in zip(pixels(screen), pixels(picture))]
    assert sum(wrong) / len(wrong) < 0.5


@pytest.mark.parametrize("scale", [1, 1.25, 1.5, 1.75, 2])
def test_pictures_line_up_with_screen_pixels(scale):
    art = card_art.PictureArt("fomin")
    art.resize(97.3, 145.95, False)
    art.aim(scale, 5, 51)  # where the table is in the window
    area = art.place(20.3, 31.7)
    for value in ((5 + area.get_x()) * scale, (51 + area.get_y()) * scale,
                  area.get_width() * scale, area.get_height() * scale):
        assert value == pytest.approx(round(value), abs=1e-3)
    assert abs(area.get_x() - 20.3) <= 0.51 / scale


def test_pictures_fill_their_card_to_the_edges():
    art = card_art.PictureArt("fomin")
    art.resize(97.3, 145.95, False)
    art.aim(1, 0, 0)
    art.draw(Gtk.Snapshot(), 0, 0, 0)
    picture = art.pictures[0]
    data, stride = download(picture)
    middle = picture.get_width() // 2 * 4
    for row in (0, picture.get_height() - 1):
        # Shrinking the artwork softens its thin outline a little, so not quite solid.
        assert data[row * stride + middle + 3] > 220
