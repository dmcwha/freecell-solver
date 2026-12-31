package io.github.dmcwha.freecell;

import static io.github.dmcwha.freecell.Boards.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StatisticsTest {
    private long now = 0;

    @Test
    void nothingPlayed() {
        assertEquals(-1, Statistics.NONE.winRate());
        assertEquals(-1, Statistics.NONE.bestMillis());
        assertEquals(-1, Statistics.NONE.fewestMoves());
    }

    @Test
    void winsAndLosses() {
        Statistics s = Statistics.NONE.withWin(300, 90).withWin(200, 120).withLoss()
                .withWin(400, 80);
        assertEquals(new Statistics(4, 3, 1, 2, 200, 80), s);
        assertEquals(75, s.winRate());
        assertEquals(99, new Statistics(1000, 999, 0, 0, -1, -1).winRate()); // rounded down
    }

    @Test
    void comeBack() {
        Statistics s = Statistics.NONE.withWin(300, 90).withLoss();
        assertEquals(s, Statistics.load(s.save()));
        assertEquals(Statistics.NONE, Statistics.load(Statistics.NONE.save()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "1 2 0 0 -1 -1", "-1 0 0 0 -1 -1", "3 1 2 2 5 5", "3 1 x 1 5 5",
            "3 1 1 1 5", "3 1 1 1 -7 5", "3 1 1 1 5 5 5", "3 0 0 0 5 5", "3 1 1 1 -1 -1"})
    void nonsenseIsRefused(String text) {
        assertThrows(IllegalArgumentException.class, () -> Statistics.load(text));
    }

    // --- which games count ---

    private Session nearlyWon() {
        Session s = new Session(1, new Game(board("", tops(13, 13, 13, 11), "KS", "QS")),
                () -> now);
        s.play(Move.parse("c1>f0"));
        now += 5000;
        return s;
    }

    private static void win(Session s) {
        s.sendHome(Place.cell(0));
        s.sendHome(Place.column(0));
        assertTrue(s.isWon());
    }

    @Test
    void aWinCountsOnce() {
        Session s = nearlyWon();
        assertEquals(Statistics.NONE, Statistics.NONE.after(s));
        win(s);
        Statistics won = Statistics.NONE.after(s);
        assertEquals(new Statistics(1, 1, 1, 1, 5000, 3), won);
        s.undo();
        assertEquals(won, won.after(s));
        s.redo();
        assertEquals(won, won.after(s));
        s.undo();
        assertFalse(s.wouldBeLost());
        assertEquals(won, won.leaving(s));
    }

    @Test
    void aWinUsingTheSolutionDoesNotCount() {
        Session s = nearlyWon();
        s.setAssisted(true);
        assertEquals(Statistics.NONE, Statistics.NONE.leaving(s));
        win(s);
        assertEquals(Statistics.NONE, Statistics.NONE.after(s));
        assertTrue(s.isCounted());
    }

    @Test
    void leavingAGameLosesItUnlessItWasNeverPlayed() {
        assertEquals(Statistics.NONE,
                Statistics.NONE.leaving(new Session(1, () -> 0)));
        assertTrue(nearlyWon().wouldBeLost());
        assertEquals(new Statistics(1, 0, 0, 0, -1, -1), Statistics.NONE.leaving(nearlyWon()));
    }
}
