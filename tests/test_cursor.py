from helpers import board

from freecell.position import cell, column, foundation
from freecell.session import Selection, move_cursor

BOARD = board("KC 7H 6S", "9C", cells="AS")


def go(start, *directions):
    for d in directions:
        start = move_cursor(BOARD, start, d)
    return start


def test_left_and_right_wrap_along_the_columns():
    assert go(Selection(column(0), 1), "right") == Selection(column(1), 1)
    assert go(Selection(column(0), 2), "left") == Selection(column(7), 1)


def test_top_row_runs_from_cells_to_foundations():
    assert go(Selection(cell(3), 1), "right") == Selection(foundation(0), 1)
    assert go(Selection(foundation(3), 1), "right") == Selection(cell(0), 1)


def test_up_takes_in_more_of_the_run_then_goes_to_the_top_row():
    at = go(Selection(column(0), 1), "up")
    assert at == Selection(column(0), 2)
    assert go(at, "up") == Selection(cell(0), 1)
    assert go(at, "down") == Selection(column(0), 1)


def test_up_from_an_empty_column():
    assert go(Selection(column(5), 1), "up") == Selection(foundation(1), 1)


def test_down_from_the_top_row_and_at_the_bottom():
    assert go(Selection(foundation(2), 1), "down") == Selection(column(6), 1)
    assert go(Selection(column(6), 1), "down") == Selection(column(6), 1)
    assert go(Selection(cell(1), 1), "up") == Selection(cell(1), 1)
