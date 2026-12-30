from freecell.cards import parse_card
from freecell.position import Position


def board(*columns, cells="", foundations=(0, 0, 0, 0)):
    """Build a position from text, e.g. board("KS QH", "3D", cells="AC").

    Foundations are the top rank per suit, in the order clubs, diamonds,
    hearts, spades. Boards need not contain a full deck.
    """
    cols = [tuple(parse_card(c) for c in col.split()) for col in columns]
    cols += [()] * (8 - len(cols))
    held = [parse_card(c) for c in cells.split()]
    held += [None] * (4 - len(held))
    return Position(tuple(cols), tuple(held), tuple(foundations))
