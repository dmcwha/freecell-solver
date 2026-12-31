package io.github.dmcwha.freecell;

import static org.junit.jupiter.api.Assertions.*;

import static io.github.dmcwha.freecell.Boards.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PositionTest {
    private static void illegal(Position position, String move) {
        Move m = Move.parse(move);
        assertFalse(position.isLegal(m));
        assertThrows(IllegalArgumentException.class, () -> position.apply(m));
    }

    @Test
    void movesARunAndLeavesTheOriginalUnchanged() {
        Position before = board("KC 7H 6S 5D", "8C");
        assertEquals(board("KC", "8C 7H 6S 5D"), before.apply(Move.parse("c0>c1x3")));
        assertEquals(board("KC 7H 6S 5D", "8C"), before);
    }

    @Test
    void equalPositionsWorkInSets() {
        Set<Position> seen = new HashSet<>();
        seen.add(board("KC", "QH"));
        assertTrue(seen.contains(board("KC", "QH")));
        assertFalse(seen.contains(board("QH", "KC")));
        assertNotEquals(board("", tops(1, 0, 0, 0), "KC"), board("", tops(0, 1, 0, 0), "KC"));
        assertNotEquals(board("QH", new int[4], "KC"), board("QD", new int[4], "KC"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"c0>c1x2", "c0>c0", "c0>c0x2", "c3>c0", "f0>c0", "h2>c0",
            "c1>h2", "c0>f0x2", "c0>c1x0", "c0>c1x-1", "c0>c8", "c0>f4", "c0>h4", "f0>f1"})
    void refuses(String move) {
        illegal(board("", tops(0, 0, 1, 0), "8S 7H", "3H"), move);
    }

    @ParameterizedTest
    @CsvSource({"0,0,false,1", "1,0,false,2", "4,0,false,5", "0,1,false,2",
            "2,1,false,6", "1,2,false,8", "4,1,true,5", "1,2,true,4", "0,1,true,1"})
    void limitsHowManyCardsMove(int free, int empty, boolean toEmpty, int limit) {
        String run = "KH QS JH TS 9H 8S 7H 6S 5H 4S 3H 2S";
        String[] cards = run.split(" ");
        String cells = "KC ".repeat(4 - free);
        for (int count : new int[] {limit, limit + 1}) {
            String[] columns = new String[8 - empty];
            java.util.Arrays.fill(columns, "KC");
            columns[0] = run;
            String dest = "c" + (8 - empty);
            if (!toEmpty) {
                String moving = cards[cards.length - count];
                int rank = Cards.rank(Cards.parse(moving));
                columns[1] = "A23456789TJQK".charAt(rank)
                        + (moving.endsWith("H") ? "C" : "D");
                dest = "c1";
            }
            Position position = board(cells, new int[4], columns);
            assertEquals(count == limit,
                    position.isLegal(Move.parse("c0>" + dest + "x" + count)));
        }
    }

    @Test
    void winning() {
        Position nearly = board("", tops(13, 13, 13, 12), "KS");
        assertFalse(nearly.isWon());
        assertTrue(nearly.apply(Move.parse("c0>h3")).isWon());
    }

    @Test
    void movesRoundTripAsText() {
        for (String text : new String[] {"c0>c1", "c7>c2x5", "f3>h0"}) {
            assertEquals(text, Move.parse(text).toString());
        }
        for (String bad : new String[] {"", "c0", "c0>", "x0>c1", "c0>c1x", "c0>c1y2", "c>c1"}) {
            assertThrows(IllegalArgumentException.class, () -> Move.parse(bad), bad);
        }
    }

    @Test
    void dealNumbersAreChecked() {
        for (int bad : new int[] {0, -1, Deals.MAX + 1}) {
            assertThrows(IllegalArgumentException.class, () -> Deals.deal(bad));
        }
        int[] picks = {11982, 5};
        int[] next = {0};
        assertEquals(5, Deals.randomNumber(() -> picks[next[0]++]));
        assertEquals(8, Deals.IMPOSSIBLE.size());
    }
}
