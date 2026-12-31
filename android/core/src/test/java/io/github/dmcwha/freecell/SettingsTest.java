package io.github.dmcwha.freecell;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SettingsTest {
    @Test
    void defaults() {
        Settings s = new Settings();
        assertTrue(s.autoPlay);
        assertFalse(s.deadEnds);
        assertEquals(Settings.Theme.SYSTEM, s.theme);
        assertEquals(Settings.Cards.BASIC, s.cards);
        assertEquals(Settings.Speed.NORMAL, s.speed);
        assertEquals(s.save(), Settings.load("").save());
    }

    @Test
    void comeBack() {
        Settings s = new Settings();
        s.autoPlay = false;
        s.deadEnds = true;
        s.theme = Settings.Theme.DARK;
        s.cards = Settings.Cards.FOMIN;
        s.speed = Settings.Speed.FAST;
        Settings copy = Settings.load(s.save());
        assertFalse(copy.autoPlay);
        assertTrue(copy.deadEnds);
        assertEquals(Settings.Theme.DARK, copy.theme);
        assertEquals(Settings.Cards.FOMIN, copy.cards);
        assertEquals(Settings.Speed.FAST, copy.speed);
    }

    @Test
    void oneBadValueDoesNotSpoilTheRest() {
        Settings s = Settings.load(
                "autoPlay maybe\ntheme PINK\nunknown 1\nspeed\n\ncards KENNARD\ndeadEnds true");
        assertTrue(s.autoPlay);
        assertTrue(s.deadEnds);
        assertEquals(Settings.Theme.SYSTEM, s.theme);
        assertEquals(Settings.Speed.NORMAL, s.speed);
        assertEquals(Settings.Cards.KENNARD, s.cards);
    }
}
