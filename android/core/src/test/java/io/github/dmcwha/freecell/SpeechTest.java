package io.github.dmcwha.freecell;

import static io.github.dmcwha.freecell.Boards.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SpeechTest {
    private static final Position BOARD = board("AS", tops(0, 0, 3, 0), "KC 7H 6S");

    private static String at(String place, int count) {
        return Speech.describe(BOARD, new Selection(Place.parse(place), count));
    }

    @Test
    void places() {
        assertEquals("6 of spades, column 1", at("c0", 1));
        assertEquals("7 of hearts and 1 card on it, column 1", at("c0", 2));
        assertEquals("king of clubs and 2 cards on it, column 1", at("c0", 3));
        assertEquals("Empty, column 5", at("c4", 1));
        assertEquals("ace of spades, free cell 1", at("f0", 1));
        assertEquals("Empty, free cell 2", at("f1", 1));
        assertEquals("3 of hearts, hearts foundation", at("h2", 1));
        assertEquals("Empty, clubs foundation", at("h0", 1));
    }

    @Test
    void moves() {
        assertEquals("6 of spades to free cell 2", Speech.describe(BOARD, Move.parse("c0>f1")));
        assertEquals("7 of hearts and 1 card on it to column 4",
                Speech.describe(BOARD, Move.parse("c0>c3x2")));
        assertEquals("queen of hearts to king of clubs, column 1",
                Speech.describe(board("KC", "QH"), Move.parse("c1>c0")));
        assertEquals("ace of spades to spades foundation",
                Speech.describe(BOARD, Move.parse("f0>h3")));
    }
}
