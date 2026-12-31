package io.github.dmcwha.freecell;

import static io.github.dmcwha.freecell.Boards.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Touching, dropping and gliding. */
class PlayTest {
    // --- touching ---

    @ParameterizedTest
    @CsvSource({"1080,1950", "2100,850", "1000,1000"})
    void everyCardCanBeTouched(float width, float height) {
        Layout layout = new Layout(width, height);
        Position deal = Deals.deal(1);
        float half = layout.cardWidth() / 2;
        for (int i = 0; i < 8; i++) {
            for (int count = 1; count <= deal.columnSize(i); count++) {
                Layout.Spot spot = layout.spot(deal, Place.column(i), count);
                assertEquals(new Selection(Place.column(i), count),
                        layout.hit(deal, spot.x() + half, spot.y() + 1));
            }
            Layout.Spot last = layout.spot(deal, Place.column(i), 1);
            assertEquals(new Selection(Place.column(i), 1), layout.hit(
                    deal, last.x() + half, last.y() + layout.cardHeight() - 1));
        }
        for (int i = 0; i < 4; i++) {
            for (Place place : List.of(Place.cell(i), Place.foundation(i))) {
                Layout.Spot spot = layout.spot(deal, place, 1);
                assertEquals(new Selection(place, 1),
                        layout.hit(deal, spot.x() + half, spot.y() + half));
            }
        }
        assertNull(layout.hit(deal, width / 2, height - 1));
    }

    @Test
    void touchingTheGapBetweenColumnsCountsAsTheNearest() {
        Layout layout = new Layout(1080, 1950);
        Position deal = Deals.deal(1);
        Layout.Spot spot = layout.spot(deal, Place.column(3), 1);
        assertEquals(Place.column(3), layout.hit(deal, spot.x() - 1, spot.y() + 5).place());
        assertEquals(Place.column(3), layout.hit(
                deal, spot.x() + layout.cardWidth() + 1, spot.y() + 5).place());
    }

    // --- dropping ---

    @ParameterizedTest
    @CsvSource({"1080,1950", "2100,850"})
    void aDroppedCardGoesToTheAllowedPlaceItCoversMost(float width, float height) {
        Layout layout = new Layout(width, height);
        Position deal = Deals.deal(1);
        Layout.Spot spot = layout.spot(deal, Place.column(2), 1);
        float x = spot.x() + layout.cardWidth() * 0.3f;
        List<Place> both = List.of(Place.column(2), Place.column(3), Place.cell(0));
        assertEquals(Place.column(2), layout.drop(x, spot.y(), both));
        assertEquals(Place.column(3), layout.drop(x, spot.y(), List.of(Place.column(3))));
        assertNull(layout.drop(x, spot.y(), List.of(Place.column(6))));
        // Anywhere down a column will do.
        assertEquals(Place.column(2),
                layout.drop(spot.x(), height - layout.cardHeight(), both));
        Layout.Spot cell = layout.spot(deal, Place.cell(0), 1);
        assertEquals(Place.cell(0), layout.drop(cell.x() + 3, cell.y() + 3, both));
    }

    // --- finding a card ---

    @Test
    void whereACardIs() {
        Position p = board("KC", tops(0, 0, 3, 0), "9C 5H", "6S");
        assertEquals(new Selection(Place.column(0), 2), Selection.of(p, Cards.parse("9C")));
        assertEquals(new Selection(Place.cell(0), 1), Selection.of(p, Cards.parse("KC")));
        assertEquals(new Selection(Place.foundation(2), 1), Selection.of(p, Cards.parse("2H")));
        assertNull(Selection.of(p, Cards.parse("QD")));
    }

    // --- gliding ---

    private static final Layout.Spot FROM = new Layout.Spot(0, 0);
    private static final Layout.Spot TO = new Layout.Spot(100, 200);

    @Test
    void thePlayersCardsGoFirstThenAutomaticOnesOneAtATime() {
        Glide glide = new Glide(Map.of(1, FROM, 2, FROM, 3, FROM, 4, FROM), List.of(3, 4));
        assertEquals(Glide.MOVE_MS + 2 * Glide.AUTOMATIC_MS, glide.duration());
        assertEquals(TO, glide.at(9, TO, 0)); // one that isn't gliding
        assertEquals(FROM, glide.at(1, TO, 0));
        assertEquals(glide.at(1, TO, 50), glide.at(2, TO, 50));
        assertTrue(glide.at(1, TO, 50).x() > 0 && glide.at(1, TO, 50).x() < 100);
        long first = Glide.MOVE_MS;
        assertEquals(TO, glide.at(1, TO, first));
        assertEquals(FROM, glide.at(3, TO, first));
        assertEquals(FROM, glide.at(4, TO, first + Glide.AUTOMATIC_MS));
        assertEquals(TO, glide.at(3, TO, first + Glide.AUTOMATIC_MS));
        assertEquals(TO, glide.at(4, TO, glide.duration()));
    }

    @Test
    void stages() {
        Glide glide = new Glide(Map.of(1, FROM, 3, FROM), List.of(3));
        assertTrue(glide.isMoving(1, 10));
        assertFalse(glide.isWaiting(1, 10));
        assertTrue(glide.isWaiting(3, 10));
        assertTrue(glide.isMoving(3, Glide.MOVE_MS + 10));
        assertFalse(glide.isMoving(1, Glide.MOVE_MS + 10));
        assertFalse(glide.isMoving(3, glide.duration()));
    }

    @Test
    void automaticCardsTakeTwiceAsLong() {
        assertEquals(Glide.MOVE_MS * 2, Glide.AUTOMATIC_MS);
        assertEquals(Glide.AUTOMATIC_MS,
                new Glide(Map.of(3, FROM), List.of(3, 5)).duration());
        assertEquals(0, new Glide(Map.of(), List.of()).duration());
    }
}
