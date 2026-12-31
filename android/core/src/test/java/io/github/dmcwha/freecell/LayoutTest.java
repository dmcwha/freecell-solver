package io.github.dmcwha.freecell;

import static io.github.dmcwha.freecell.Boards.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LayoutTest {
    // Roughly the room on a Galaxy S24 FE, less the system bars and a row of buttons.
    private static final Layout UPRIGHT = new Layout(1080, 1950);
    private static final Layout SIDEWAYS = new Layout(2100, 850);

    /** The longest column possible: six dealt cards under a full run. */
    private static final Position LONG = board("KS ".repeat(19).trim());

    private static List<Place> places() {
        List<Place> places = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            places.add(Place.cell(i));
            places.add(Place.foundation(i));
        }
        for (int i = 0; i < 8; i++) {
            places.add(Place.column(i));
        }
        return places;
    }

    private static boolean overlap(Layout layout, Layout.Spot a, Layout.Spot b) {
        return Math.abs(a.x() - b.x()) < layout.cardWidth()
                && Math.abs(a.y() - b.y()) < layout.cardHeight();
    }

    @ParameterizedTest
    @CsvSource({"1080,1950", "2100,850", "1000,1000", "300,2000", "2000,300", "1300,1000"})
    void everythingFitsWithoutOverlapping(float width, float height) {
        Layout layout = new Layout(width, height);
        List<Layout.Spot> spots = new ArrayList<>();
        for (Place place : places()) {
            spots.add(layout.spot(LONG, place, 19));
        }
        for (int i = 0; i < spots.size(); i++) {
            for (int j = 0; j < i; j++) {
                assertFalse(overlap(layout, spots.get(i), spots.get(j)), i + " and " + j);
            }
        }
        for (int count = 1; count <= 19; count++) {
            spots.add(layout.spot(LONG, Place.column(0), count));
        }
        for (Layout.Spot spot : spots) {
            assertTrue(spot.x() >= 0 && spot.x() + layout.cardWidth() <= width, "" + spot);
            assertTrue(spot.y() >= 0 && spot.y() + layout.cardHeight() <= height, "" + spot);
        }
    }

    @Test
    void cardsUprightUseNearlyAllTheWidth() {
        assertTrue(UPRIGHT.cardWidth() * 8 > 1080 * 0.92);
    }

    @Test
    void cornersAreNeverCoveredUpright() {
        float shown = UPRIGHT.spot(LONG, Place.column(0), 1).y()
                - UPRIGHT.spot(LONG, Place.column(0), 2).y();
        assertEquals(UPRIGHT.cardHeight() * Layout.FAN, shown, 0.01);
    }

    @Test
    void cornersOfAFreshDealAreNotCoveredSideways() {
        Position deal = Deals.deal(1);
        float shown = SIDEWAYS.spot(deal, Place.column(0), 1).y()
                - SIDEWAYS.spot(deal, Place.column(0), 2).y();
        assertEquals(SIDEWAYS.cardHeight() * Layout.FAN, shown, 0.01);
    }

    @Test
    void topRowUprightAndSidesWhenSideways() {
        Position deal = Deals.deal(1);
        Layout.Spot column = UPRIGHT.spot(deal, Place.column(0), 7);
        assertTrue(UPRIGHT.spot(deal, Place.cell(0), 1).y() < column.y());
        assertEquals(UPRIGHT.spot(deal, Place.cell(0), 1).y(),
                UPRIGHT.spot(deal, Place.foundation(3), 1).y());

        float first = SIDEWAYS.spot(deal, Place.column(0), 1).x();
        float last = SIDEWAYS.spot(deal, Place.column(7), 1).x();
        for (int i = 0; i < 4; i++) {
            assertTrue(SIDEWAYS.spot(deal, Place.cell(i), 1).x() < first);
            assertTrue(SIDEWAYS.spot(deal, Place.foundation(i), 1).x() > last);
        }
    }
}
