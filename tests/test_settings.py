import pytest

from freecell.settings import Settings


def test_defaults():
    s = Settings()
    assert (s.auto_play, s.dead_ends, s.theme, s.speed) == (True, False, "system", 1)


def test_round_trip():
    s = Settings(auto_play=False, dead_ends=True, theme="dark", speed=2, width=700,
                 height=500, maximized=True)
    assert Settings.from_dict(s.to_dict()) == s


@pytest.mark.parametrize("bad", [
    {"theme": "pink"}, {"speed": 9}, {"speed": "fast"}, {"auto_play": "yes"},
    {"width": -5}, {"width": True}, {"unknown": 1}, {"theme": None}, {"theme": []}])
def test_bad_values_fall_back_to_the_default(bad):
    assert Settings.from_dict(bad) == Settings()


def test_one_bad_value_does_not_spoil_the_rest():
    assert Settings.from_dict({"theme": "dark", "speed": -1}) == Settings(theme="dark")
