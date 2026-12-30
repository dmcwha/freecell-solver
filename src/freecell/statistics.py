"""The player's record over all games."""

from dataclasses import asdict, dataclass, replace


@dataclass(frozen=True)
class Statistics:
    played: int = 0
    won: int = 0
    streak: int = 0
    best_streak: int = 0
    best_time: float | None = None  # seconds
    fewest_moves: int | None = None

    @property
    def win_rate(self) -> int | None:
        """Whole per cent, rounded down so that 100 means every game."""
        return 100 * self.won // self.played if self.played else None

    def with_win(self, seconds: float, moves: int) -> "Statistics":
        streak = self.streak + 1
        return Statistics(
            self.played + 1, self.won + 1, streak, max(streak, self.best_streak),
            seconds if self.best_time is None else min(seconds, self.best_time),
            moves if self.fewest_moves is None else min(moves, self.fewest_moves))

    def with_loss(self) -> "Statistics":
        return replace(self, played=self.played + 1, streak=0)

    def to_dict(self) -> dict:
        return asdict(self)

    @classmethod
    def from_dict(cls, data: dict) -> "Statistics":
        """Read saved statistics, starting afresh if they make no sense."""
        s = cls(**{name: data[name] for name in cls.__dataclass_fields__ if name in data})
        counts = (s.played, s.won, s.streak, s.best_streak)
        if not all(type(n) is int and n >= 0 for n in counts):
            return cls()
        if not s.streak <= s.best_streak <= s.won <= s.played:
            return cls()
        if not (s.best_time is None or type(s.best_time) in (int, float)):
            return cls()
        if not (s.fewest_moves is None or type(s.fewest_moves) is int):
            return cls()
        return s
