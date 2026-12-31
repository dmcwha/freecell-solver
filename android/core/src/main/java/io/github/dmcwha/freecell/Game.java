package io.github.dmcwha.freecell;

import java.util.ArrayList;
import java.util.List;

/** A game in progress: the current position with undo and redo. */
final class Game {
    /** One step of the history. The move is the player's own, and led to position. */
    record Entry(Position position, int moveCount, List<Integer> automaticCards, Move move) {}

    private final List<Entry> history = new ArrayList<>();
    private int current = 0;

    Game(Position start) {
        history.add(new Entry(start, 0, List.of(), null));
    }

    private Entry entry() {
        return history.get(current);
    }

    Position position() {
        return entry().position();
    }

    /** Moves made so far, including automatic ones. */
    int moveCount() {
        return entry().moveCount();
    }

    /** The cards that went home by themselves after the latest move. */
    List<Integer> automaticCards() {
        return entry().automaticCards();
    }

    /** The player's move that led to the current position, or null at the start. */
    Move lastMove() {
        return entry().move();
    }

    boolean canUndo() {
        return current > 0;
    }

    boolean canRedo() {
        return current < history.size() - 1;
    }

    /** Plays a move, then any safe cards, all undone together as one. */
    void play(Move move, boolean autoPlay) {
        Position after = position().apply(move); // throws before history is touched
        List<Integer> automatic = new ArrayList<>();
        if (autoPlay) {
            Move safe;
            while ((safe = AutoPlay.nextSafeMove(after)) != null) {
                automatic.add(after.cardsToMove(safe.source(), 1)[0]);
                after = after.apply(safe);
            }
        }
        int count = moveCount() + 1 + automatic.size();
        history.subList(current + 1, history.size()).clear();
        history.add(new Entry(after, count, List.copyOf(automatic), move));
        current++;
    }

    /** Every step after the start, including those that can be redone. */
    List<Entry> steps() {
        return history.subList(1, history.size());
    }

    /** How many of steps() are done. */
    int stepsDone() {
        return current;
    }

    void undo() {
        if (!canUndo()) {
            throw new IllegalStateException("nothing to undo");
        }
        current--;
    }

    void redo() {
        if (!canRedo()) {
            throw new IllegalStateException("nothing to redo");
        }
        current++;
    }
}
