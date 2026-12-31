package io.github.dmcwha.freecell;

import static org.junit.jupiter.api.Assertions.*;

import static io.github.dmcwha.freecell.Boards.*;

import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SessionTest {
    private long now = 100_000;

    private Session on(Position position) {
        return new Session(1, new Game(position), () -> now);
    }

    private static Selection pick(String place, int count) {
        return new Selection(Place.parse(place), count);
    }

    private static boolean tap(Session session, String place) {
        return session.tap(Place.parse(place), 1);
    }

    // --- selecting and moving ---

    @Test
    void tapACardThenItsTarget() {
        Session s = on(board("9C 5H", "6S"));
        assertFalse(tap(s, "c0"));
        assertEquals(pick("c0", 1), s.selection());
        assertTrue(tap(s, "c1"));
        assertEquals(board("9C", "6S 5H"), s.position());
        assertNull(s.selection());
    }

    @Test
    void tappingTheSelectionAgainClearsIt() {
        Session s = on(board("KC"));
        tap(s, "c0");
        tap(s, "c0");
        assertNull(s.selection());
    }

    @Test
    void tappingAnImpossibleTargetSelectsThatInstead() {
        Session s = on(board("5H", "9C"));
        tap(s, "c0");
        assertFalse(tap(s, "c1"));
        assertEquals(pick("c1", 1), s.selection());
        assertFalse(tap(s, "h2"));
        assertNull(s.selection());
    }

    @Test
    void cardsThatCannotBePickedUpAreNotSelected() {
        Session s = on(board("KC 7H 6S"));
        s.tap(Place.parse("c0"), 3);
        assertNull(s.selection());
        tap(s, "c4");
        assertNull(s.selection());
        s.tap(Place.parse("c0"), 2);
        assertEquals(pick("c0", 2), s.selection());
    }

    @Test
    void sendingHome() {
        Session s = on(board("AH", tops(0, 0, 0, 0), "5H AS"));
        assertTrue(s.canSendHome(Place.parse("c0")));
        assertTrue(s.sendHome(Place.parse("c0")));
        assertTrue(s.sendHome(Place.parse("f0")));
        assertFalse(s.canSendHome(Place.parse("c0")));
        assertFalse(s.canSendHome(Place.parse("c4")));
        assertFalse(s.canSendHome(Place.parse("h2")));
        assertFalse(s.sendHome(Place.parse("c0")));
        assertFalse(s.sendHome(Place.parse("f1")));
        assertEquals(board("", tops(0, 0, 1, 1), "5H"), s.position());
    }

    @Test
    void targetsForDragging() {
        Session s = on(board("AC AD AH", new int[4],
                "5H", "6S", "9C", "KC", "KD", "KH", "KS", "QS"));
        assertEquals(Set.of(Place.parse("c1"), Place.parse("f3")),
                Set.copyOf(s.targets(Place.parse("c0"), 1)));
        assertEquals(List.of(), s.targets(Place.parse("c0"), 2));
    }

    @Test
    void safeCardsFollowAndAreUndoneTogether() {
        Session s = on(board("2S AS 9H", "3D"));
        s.setAutoPlay(true);
        s.play(Move.parse("c0>f0"));
        assertEquals(3, s.moveCount());
        assertEquals(List.of(Cards.parse("AS"), Cards.parse("2S")), s.automaticCards());
        s.undo();
        assertEquals(board("2S AS 9H", "3D"), s.position());
        assertEquals(0, s.moveCount());
        assertFalse(s.canUndo());
        assertTrue(s.wasPlayed());
        s.redo();
        assertEquals(3, s.moveCount());
    }

    @Test
    void undoWithNothingToUndoIsHarmless() {
        Session s = on(Deals.deal(1));
        s.undo();
        s.redo();
        assertEquals(Deals.deal(1), s.position());
        assertFalse(s.wasPlayed());
    }

    @Test
    void aNewMoveDiscardsRedoButAnIllegalOneDoesNot() {
        Session s = on(Deals.deal(1));
        s.play(Move.parse("c0>f0"));
        s.undo();
        assertThrows(IllegalArgumentException.class, () -> s.play(Move.parse("c0>c1")));
        assertTrue(s.canRedo());
        s.play(Move.parse("c1>f0"));
        assertFalse(s.canRedo());
    }

    // --- timer ---

    @Test
    void timerRunsFromTheFirstMoveExceptWhilePaused() {
        Session s = on(Deals.deal(1));
        now += 50_000;
        s.pause();
        s.resume();
        assertEquals(0, s.elapsedMillis());
        s.play(Move.parse("c0>f0"));
        now += 5_000;
        s.pause();
        s.pause();
        now += 100_000;
        assertEquals(5_000, s.elapsedMillis());
        s.resume();
        s.resume();
        now += 2_000;
        assertEquals(7_000, s.elapsedMillis());
    }

    @Test
    void timerStopsOnWinning() {
        Session s = on(board("", tops(13, 13, 13, 11), "QS KS"));
        s.play(Move.parse("c0>f0"));
        now += 5_000;
        s.sendHome(Place.parse("c0"));
        s.sendHome(Place.parse("f0"));
        now += 50_000;
        assertTrue(s.isWon());
        assertEquals(5_000, s.elapsedMillis());
    }

    // --- saving ---

    @Test
    void everythingComesBackIncludingUndoAndRedo() {
        Random random = new Random(7);
        for (int round = 0; round < 60; round++) {
            Session s = new Session(1 + random.nextInt(Deals.MAX), () -> now);
            int moves = random.nextInt(30);
            for (int i = 0; i < moves && !s.position().legalMoves().isEmpty(); i++) {
                List<Move> legal = s.position().legalMoves();
                s.setAutoPlay(random.nextBoolean());
                s.play(legal.get(random.nextInt(legal.size())));
            }
            for (int i = random.nextInt(5); i > 0; i--) {
                s.undo();
            }
            Session copy = Session.load(s.save(), () -> now);
            assertEquals(s.dealNumber(), copy.dealNumber());
            while (s.canUndo()) {
                same(s, copy);
                s.undo();
                copy.undo();
            }
            while (s.canRedo()) {
                same(s, copy);
                s.redo();
                copy.redo();
            }
            same(s, copy);
        }
    }

    private static void same(Session a, Session b) {
        assertEquals(a.position(), b.position());
        assertEquals(a.moveCount(), b.moveCount());
        assertEquals(a.automaticCards(), b.automaticCards());
        assertEquals(a.canUndo(), b.canUndo());
        assertEquals(a.canRedo(), b.canRedo());
    }

    @Test
    void timeAndMarksComeBackAndTheTimerWaits() {
        Session s = new Session(5, () -> now);
        s.play(Move.parse("c0>f0"));
        now += 12_000;
        s.setAssisted(true);
        s.setCounted(true);
        Session copy = Session.load(s.save(), () -> now);
        now += 100_000;
        assertEquals(12_000, copy.elapsedMillis());
        copy.resume();
        now += 3_000;
        assertEquals(15_000, copy.elapsedMillis());
        assertTrue(copy.isAssisted());
        assertTrue(copy.isCounted());
    }

    @Test
    void aReopenedGameKeepsItsTimerPausedEvenIfPlayed() {
        Session s = new Session(5, () -> now);
        s.play(Move.parse("c0>f0"));
        Session copy = Session.load(s.save(), () -> now);
        copy.play(Move.parse("c1>f1"));
        now += 9_000;
        assertEquals(0, copy.elapsedMillis());
    }

    private static final String GOOD = "freecell 1\ndeal 1\nmoves c0>f0 c1>f1+\ncurrent 1\n"
            + "elapsed 10\nassisted false\ncounted false\n";

    @ParameterizedTest
    @ValueSource(strings = {"deal 1=>deal 0", "deal 1=>deal x", "deal 1=>", "c0>f0=>c0>c1",
            "c0>f0=>zz", "current 1=>current 3", "current 1=>current -1", "elapsed 10=>elapsed -1",
            "elapsed 10=>elapsed", "freecell 1=>freecell 2", "assisted false=>assisted maybe"})
    void aNonsenseSaveIsRefused(String change) {
        assertEquals(1, Session.load(GOOD, () -> now).moveCount());
        int split = change.indexOf("=>");
        String bad = GOOD.replace(change.substring(0, split), change.substring(split + 2));
        assertNotEquals(GOOD, bad);
        assertThrows(IllegalArgumentException.class, () -> Session.load(bad, () -> now));
        assertThrows(IllegalArgumentException.class, () -> Session.load("", () -> now));
    }
}
