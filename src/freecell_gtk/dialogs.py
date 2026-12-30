"""The preferences and statistics dialogs."""

from gi.repository import Adw, Gtk

from freecell.decks import DECKS
from freecell.settings import THEMES
from freecell.statistics import Statistics


def clock_text(seconds: float) -> str:
    minutes, seconds = divmod(int(seconds), 60)
    hours, minutes = divmod(minutes, 60)
    return f"{hours}:{minutes:02}:{seconds:02}" if hours else f"{minutes}:{seconds:02}"


class Preferences(Adw.PreferencesDialog):
    """Shows the window's settings, changing them as soon as they are touched."""

    def __init__(self, window):
        super().__init__(title="Preferences")
        settings = window.settings
        self.auto_play = Adw.SwitchRow(
            title="Play Safe Cards Automatically",
            subtitle="Send cards to the foundations once they can’t be needed again",
            active=settings.auto_play)
        self.dead_ends = Adw.SwitchRow(
            title="Warn About Dead Ends",
            subtitle="Say so when the game can no longer be won",
            active=settings.dead_ends)
        for row, action in ((self.auto_play, "auto-play"), (self.dead_ends, "dead-ends")):
            row.connect("notify::active", lambda row, _, name=action:
                        window.switch(name, row.get_active()))
        self.theme = Adw.ComboRow(
            title="Theme", model=Gtk.StringList.new(["Follow System", "Light", "Dark"]),
            selected=THEMES.index(settings.theme))
        self.theme.connect("notify::selected", lambda row, _:
                           window.set_theme(THEMES[row.get_selected()]))
        self.deck = Adw.ComboRow(
            title="Cards",
            model=Gtk.StringList.new([deck.label for deck in DECKS.values()]),
            selected=list(DECKS).index(settings.deck))
        self.deck.connect("notify::selected", lambda row, _:
                          window.set_deck(list(DECKS)[row.get_selected()]))

        page = Adw.PreferencesPage()
        for title, rows in (("Playing", (self.auto_play, self.dead_ends)),
                            ("Appearance", (self.deck, self.theme))):
            group = Adw.PreferencesGroup(title=title)
            for row in rows:
                group.add(row)
            page.add(group)
        self.add(page)


class StatisticsDialog(Adw.PreferencesDialog):
    def __init__(self, statistics: Statistics, on_reset):
        super().__init__(title="Statistics")
        self._on_reset = on_reset
        s = statistics
        self.values = {
            "Games Played": str(s.played),
            "Games Won": str(s.won),
            "Win Rate": "–" if s.win_rate is None else f"{s.win_rate}%",
            "Current Streak": str(s.streak),
            "Best Streak": str(s.best_streak),
            "Best Time": "–" if s.best_time is None else clock_text(s.best_time),
            "Fewest Moves": "–" if s.fewest_moves is None else str(s.fewest_moves),
        }
        numbers = Adw.PreferencesGroup(
            description="Games played with Show Solution are left out.")
        for title, value in self.values.items():
            row = Adw.ActionRow(title=title)
            row.add_suffix(Gtk.Label(label=value, css_classes=["numeric"]))
            numbers.add(row)
        self.reset = Adw.ButtonRow(title="Reset Statistics…", sensitive=s.played > 0)
        self.reset.add_css_class("destructive-action")
        self.reset.connect("activated", lambda _row: self._confirm_reset())
        actions = Adw.PreferencesGroup()
        actions.add(self.reset)
        page = Adw.PreferencesPage()
        page.add(numbers)
        page.add(actions)
        self.add(page)

    def _confirm_reset(self):
        dialog = Adw.AlertDialog(
            heading="Reset Statistics?", body="This can’t be undone.",
            default_response="cancel", close_response="cancel")
        dialog.add_response("cancel", "Cancel")
        dialog.add_response("reset", "Reset")
        dialog.set_response_appearance("reset", Adw.ResponseAppearance.DESTRUCTIVE)

        def respond(_dialog, response):
            if response == "reset":
                self._on_reset()
                self.close()
        dialog.connect("response", respond)
        dialog.present(self)
