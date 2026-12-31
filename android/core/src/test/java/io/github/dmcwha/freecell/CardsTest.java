package io.github.dmcwha.freecell;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CardsTest {
    @Test
    void namesRoundTripForTheWholeDeck() {
        for (int card = 0; card < 52; card++) {
            assertEquals(card, Cards.parse(Cards.name(card)));
        }
        assertEquals("AC", Cards.name(0));
        assertEquals("KS", Cards.name(51));
    }

    @Test
    void ranksSuitsAndColours() {
        int ten = Cards.parse("TD");
        assertEquals(10, Cards.rank(ten));
        assertEquals(Cards.DIAMONDS, Cards.suit(ten));
        assertTrue(Cards.isRed(ten));
        assertTrue(Cards.isRed(Cards.parse("5H")));
        assertFalse(Cards.isRed(Cards.parse("5C")));
        assertFalse(Cards.isRed(Cards.parse("5S")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "A", "1C", "AX", "10H", "ACC"})
    void refusesBadNames(String bad) {
        assertThrows(IllegalArgumentException.class, () -> Cards.parse(bad));
    }
}
