import pytest

from freecell.cli import main


def test_prints_a_solution(capsys):
    assert main(["1"]) == 0
    out = capsys.readouterr().out
    assert "Deal 1: solved" in out
    assert "foundation" in out


def test_reports_giving_up(capsys):
    assert main(["11982", "--max-positions", "100"]) == 1
    assert "Deal 11982: gave up" in capsys.readouterr().out


@pytest.mark.parametrize("args", [["0"], ["x"], ["1", "--max-positions", "0"]])
def test_rejects_bad_arguments(args, capsys):
    with pytest.raises(SystemExit) as stop:
        main(args)
    assert stop.value.code == 2
