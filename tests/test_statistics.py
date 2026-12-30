import pytest

from freecell.statistics import Statistics


def test_nothing_played():
    s = Statistics()
    assert s.played == s.won == 0
    assert s.win_rate is None and s.best_time is None and s.fewest_moves is None


def test_wins_and_losses():
    s = Statistics().with_win(300, 90).with_win(200, 120).with_loss().with_win(400, 80)
    assert (s.played, s.won, s.win_rate) == (4, 3, 75)
    assert (s.streak, s.best_streak) == (1, 2)
    assert (s.best_time, s.fewest_moves) == (200, 80)


def test_a_win_rate_is_never_rounded_up_to_perfect():
    s = Statistics(played=1000, won=999)
    assert s.win_rate == 99


def test_round_trip():
    s = Statistics().with_win(300.5, 90).with_loss()
    assert Statistics.from_dict(s.to_dict()) == s
    assert Statistics.from_dict({}) == Statistics()


@pytest.mark.parametrize("bad", [
    {"played": 1, "won": 2}, {"played": -1}, {"played": "3"}, {"best_time": "x"},
    {"played": 3, "won": 1, "streak": 2}, {"played": True}])
def test_nonsense_starts_afresh(bad):
    assert Statistics.from_dict(bad) == Statistics()
