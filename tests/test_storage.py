import json

import pytest

from freecell.storage import Store


def test_nothing_saved_yet(tmp_path):
    assert Store(tmp_path / "new").load("game") == {}


def test_saves_and_loads(tmp_path):
    folder = tmp_path / "a" / "b"
    assert Store(folder).save("game", {"deal": 5})
    assert Store(folder).load("game") == {"deal": 5}
    assert Store(folder).load("settings") == {}
    assert [p.name for p in folder.iterdir()] == ["game.json"]  # no leftovers


@pytest.mark.parametrize("damage", ["", "{", "[1]", "\x00", '{"a": 1'])
def test_a_damaged_file_is_set_aside_not_lost(tmp_path, damage):
    (tmp_path / "game.json").write_text(damage)
    store = Store(tmp_path)
    assert store.load("game") == {}
    assert (tmp_path / "game.json.damaged").read_text() == damage
    assert store.save("game", {"deal": 1}) and store.load("game") == {"deal": 1}


def test_failing_to_save_is_reported_not_fatal(tmp_path):
    (tmp_path / "file").write_text("in the way")
    store = Store(tmp_path / "file")
    assert not store.save("game", {})
    assert store.load("game") == {}


def test_a_failed_save_keeps_the_old_file(tmp_path):
    store = Store(tmp_path)
    store.save("game", {"deal": 1})
    with pytest.raises(TypeError):
        store.save("game", {"deal": object()})
    assert json.loads((tmp_path / "game.json").read_text()) == {"deal": 1}


def test_remove(tmp_path):
    store = Store(tmp_path)
    store.save("game", {"deal": 1})
    store.remove("game")
    store.remove("game")
    assert store.load("game") == {}
