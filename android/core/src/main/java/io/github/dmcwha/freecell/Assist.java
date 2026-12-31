package io.github.dmcwha.freecell;

import java.util.function.LongSupplier;

/**
 * Hints, playing out the solution, and noticing dead ends. Call changed() after every change
 * to the game, and tick() often for as long as needsTicks().
 */
public final class Assist {
    /** What this needs from the screen. */
    public interface Table {
        Session session();

        /** Makes a move, then calls changed(). */
        void play(Move move);

        boolean isGliding();

        void showHint(Move move);

        /** Shows a short message. */
        void tell(String message);
    }

    static final String NO_WIN = "This position can\u2019t be won. Undo and try another way.";
    static final String NO_WIN_AT_ALL = "This deal can\u2019t be won";
    static final String NO_ANSWER = "Couldn\u2019t find a solution from here";
    /** So that quick answers don't flash a message. */
    private static final int SEARCH_SHOWN_AFTER = 400;

    private final Table table;
    private final Guide guide;
    private final LongSupplier clock;
    private Position seen;
    private boolean notices;
    private boolean hintWanted;
    private boolean showing;
    private boolean playing;
    private boolean stepping; // while the solution itself moves cards
    private long askedAt;
    private long nextStepAt;
    private Settings.Speed speed = Settings.Speed.NORMAL;

    public Assist(Table table, Guide guide, LongSupplier clock) {
        this.table = table;
        this.guide = guide;
        this.clock = clock;
        seen = table.session().position();
    }

    // --- what the player asks for ---

    public void hint() {
        hintWanted = true;
        ask();
    }

    public void showSolution() {
        showing = true;
        play();
    }

    public void playOrPause() {
        if (playing) {
            pause();
        } else if (showing) {
            play();
        }
    }

    private void play() {
        playing = true;
        nextStepAt = clock.getAsLong();
        ask();
    }

    public void pause() {
        playing = false;
    }

    /** Plays the next move of the solution, if it is known. */
    public void step() {
        Move move = guide.nextMove(table.session().position());
        if (move == null) {
            return;
        }
        nextStepAt = clock.getAsLong() + speed.millis;
        table.session().setAssisted(true);
        stepping = true;
        try {
            table.play(move);
        } finally {
            stepping = false;
        }
    }

    public void stopSolution() {
        showing = false;
        playing = false;
        if (!hintWanted && !notices) {
            guide.stop();
        }
    }

    /** Drops any search. Call when finished with the game. */
    public void close() {
        guide.stop();
    }

    public void setSpeed(Settings.Speed speed) {
        this.speed = speed;
    }

    public void setNotices(boolean on) {
        notices = on;
        checkForDeadEnd();
    }

    // --- how things stand ---

    /** Whether the solution is being shown, even if paused. */
    public boolean isShowing() {
        return showing;
    }

    public boolean isPlaying() {
        return playing;
    }

    /** Whether the latest move is the solution's own. */
    public boolean isStepping() {
        return stepping;
    }

    public boolean canStep() {
        return showing && guide.nextMove(table.session().position()) != null;
    }

    /** Whether the player has been waiting a moment for an answer. */
    public boolean isSearching() {
        return (hintWanted || showing) && guide.isWorking()
                && clock.getAsLong() - askedAt > SEARCH_SHOWN_AFTER;
    }

    /** Whether to say that the game can't be won from here. */
    public boolean isDeadEnd() {
        return notices
                && guide.verdict(table.session().position()) == Solver.Status.UNSOLVABLE;
    }

    public boolean needsTicks() {
        return guide.isWorking() || playing || hintWanted;
    }

    // --- following the game ---

    public void changed() {
        Position position = table.session().position();
        if (position.equals(seen)) {
            return;
        }
        seen = position;
        hintWanted = false;
        if (!stepping || position.isWon()) {
            showing = false;
            playing = false;
        }
        if (showing) {
            guide.lookInto(position); // known already, except in odd cases
        } else {
            guide.stop();
        }
        checkForDeadEnd();
    }

    public void tick() {
        guide.update();
        Position position = table.session().position();
        Solver.Status verdict = guide.verdict(position);
        if (verdict == null) {
            return;
        }
        boolean hint = hintWanted;
        hintWanted = false;
        if (verdict == Solver.Status.SOLVED) {
            if (hint) {
                table.showHint(guide.nextMove(position));
            } else if (playing && !table.isGliding() && clock.getAsLong() >= nextStepAt) {
                step();
            }
        } else if (hint || showing) {
            showing = false;
            playing = false;
            table.tell(verdict == Solver.Status.GAVE_UP ? NO_ANSWER
                    : table.session().canUndo() ? NO_WIN : NO_WIN_AT_ALL);
        }
    }

    private void ask() {
        askedAt = clock.getAsLong();
        guide.lookInto(table.session().position());
    }

    private void checkForDeadEnd() {
        if (notices && !table.session().isWon()) {
            guide.lookInto(table.session().position());
        }
    }
}
