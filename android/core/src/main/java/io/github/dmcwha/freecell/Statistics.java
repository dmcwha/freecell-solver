package io.github.dmcwha.freecell;

import java.util.Arrays;

/** The player's record over all games. The best time and fewest moves are -1 until a win. */
public record Statistics(int played, int won, int streak, int bestStreak, long bestMillis,
        long fewestMoves) {
    public static final Statistics NONE = new Statistics(0, 0, 0, 0, -1, -1);

    /** Whole per cent, rounded down so that 100 means every game, or -1 if none. */
    public int winRate() {
        return played == 0 ? -1 : (int) (100L * won / played);
    }

    Statistics withWin(long millis, int moves) {
        return new Statistics(played + 1, won + 1, streak + 1, Math.max(streak + 1, bestStreak),
                won == 0 ? millis : Math.min(millis, bestMillis),
                won == 0 ? moves : Math.min(moves, fewestMoves));
    }

    Statistics withLoss() {
        return new Statistics(played + 1, won, 0, bestStreak, bestMillis, fewestMoves);
    }

    /** Call after each change to a game. A win counts once, unless the solution was used. */
    public Statistics after(Session session) {
        if (!session.isWon() || session.isCounted()) {
            return this;
        }
        session.setCounted(true);
        return session.isAssisted() ? this
                : withWin(session.elapsedMillis(), session.moveCount());
    }

    /** Call when a game is left for a different deal. */
    public Statistics leaving(Session session) {
        return session.wouldBeLost() ? withLoss() : this;
    }

    public String save() {
        return played + " " + won + " " + streak + " " + bestStreak + " " + bestMillis + " "
                + fewestMoves;
    }

    /** Reads what save() wrote, or throws IllegalArgumentException. */
    public static Statistics load(String text) {
        long[] n = Arrays.stream(text.trim().split(" ")).mapToLong(Long::parseLong).toArray();
        if (n.length != 6 || n[2] < 0 || n[2] > n[3] || n[3] > n[1] || n[1] > n[0]
                || n[0] > Integer.MAX_VALUE || n[1] > 0 != n[4] >= 0 || n[1] > 0 != n[5] >= 0) {
            throw new IllegalArgumentException("not statistics: " + text);
        }
        return new Statistics((int) n[0], (int) n[1], (int) n[2], (int) n[3], n[4], n[5]);
    }
}
