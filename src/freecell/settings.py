"""What the player has chosen, kept between runs."""

from dataclasses import asdict, dataclass, fields

from .decks import DECKS

THEMES = ("system", "light", "dark")
SPEED_COUNT = 3


@dataclass
class Settings:
    auto_play: bool = True
    dead_ends: bool = False
    theme: str = "system"
    deck: str = "basic"
    speed: int = 1  # which of the solution speeds, slowest first
    width: int = 900
    height: int = 700
    maximized: bool = False

    def to_dict(self) -> dict:
        return asdict(self)

    @classmethod
    def from_dict(cls, data: dict) -> "Settings":
        """Read saved settings, ignoring any that make no sense."""
        allowed = {
            "theme": lambda v: v in THEMES,
            "deck": lambda v: v in DECKS,
            "speed": lambda v: 0 <= v < SPEED_COUNT,
            "width": lambda v: 0 < v < 100_000,
            "height": lambda v: 0 < v < 100_000,
        }
        good = {}
        for field in fields(cls):
            value = data.get(field.name)
            if type(value) is field.type and allowed.get(field.name, lambda v: True)(value):
                good[field.name] = value
        return cls(**good)
