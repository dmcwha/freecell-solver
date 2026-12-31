package io.github.dmcwha.freecell;

import java.util.Arrays;
import java.util.Set;
import java.util.function.IntSupplier;

/** Numbered deals matching Microsoft FreeCell. */
public final class Deals {
    public static final int MAX = 1_000_000;
    /** The only deals that can't be won. */
    public static final Set<Integer> IMPOSSIBLE =
            Set.of(11982, 146692, 186216, 455889, 495505, 512118, 517776, 781948);

    private Deals() {}

    public static Position deal(int number) {
        if (number < 1 || number > MAX) {
            throw new IllegalArgumentException("deal number must be from 1 to " + MAX);
        }
        int[] deck = new int[52];
        for (int i = 0; i < 52; i++) {
            deck[i] = i;
        }
        int[][] columns = new int[Position.COLUMNS][0];
        // Reproduces the shuffle in Microsoft's C runtime rand(). Letting the
        // multiplication overflow is fine, as only the low 31 bits are kept.
        int seed = number;
        for (int dealt = 0; dealt < 52; dealt++) {
            int left = 52 - dealt;
            seed = (seed * 214013 + 2531011) & Integer.MAX_VALUE;
            int pick = (seed >> 16) % left;
            int card = deck[pick];
            deck[pick] = deck[left - 1];
            int column = dealt % Position.COLUMNS;
            int size = columns[column].length;
            columns[column] = Arrays.copyOf(columns[column], size + 1);
            columns[column][size] = card;
        }
        int[] cells = new int[Position.CELLS];
        Arrays.fill(cells, Position.EMPTY);
        return new Position(columns, cells, new int[Position.SUITS]);
    }

    /** A deal that can be won, from a source of random numbers from 1 to MAX. */
    public static int randomNumber(IntSupplier pick) {
        int number;
        do {
            number = pick.getAsInt();
        } while (IMPOSSIBLE.contains(number));
        return number;
    }
}
