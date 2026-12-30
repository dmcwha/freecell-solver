from pathlib import Path
from xml.etree import ElementTree

import pytest

from freecell.cards import card_name
from freecell.decks import DECKS
from freecell.settings import Settings

FOLDER = Path(__file__).parent.parent / "src/freecell_gtk/decks"
PICTURES = [name for name, deck in DECKS.items() if deck.has_pictures]


def test_the_choices():
    assert list(DECKS) == ["basic", "kennard", "fomin"]
    assert PICTURES == ["kennard", "fomin"]
    assert Settings().deck == "basic"
    assert Settings.from_dict({"deck": "fomin"}).deck == "fomin"
    assert Settings.from_dict({"deck": "../secrets"}).deck == "basic"


@pytest.mark.parametrize("name", PICTURES)
def test_every_card_has_a_clean_picture_of_the_right_shape(name):
    files = {p.stem: p for p in (FOLDER / name).glob("*.svg")}
    assert set(files) == {card_name(c) for c in range(52)}
    for path in files.values():
        root = ElementTree.parse(path).getroot()
        _, _, width, height = map(float, root.get("viewBox").split())
        assert height / width == pytest.approx(DECKS[name].aspect), path
        tags = {el.tag.split("}")[-1] for el in root.iter()}
        assert not tags & {"script", "text", "image", "foreignObject"}, path


def test_the_pictures_are_credited():
    credits = (FOLDER / "README.md").read_text()
    assert "Adrian Kennard" in credits and "Dmitry Fomin" in credits
    assert "CC0" in credits
