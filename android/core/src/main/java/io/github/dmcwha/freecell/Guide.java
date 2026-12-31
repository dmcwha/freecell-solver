package io.github.dmcwha.freecell;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Works out what to do next, remembering every solution and dead end found. It looks into one
 * position at a time. Call update() regularly meanwhile.
 */
public final class Guide {
    /** A search under way. */
    public interface Search {
        /** The result if it is ready, or null, without waiting. */
        Solver.Result poll();

        void cancel();
    }

    private final Function<Position, Search> solver;
    private final Map<Position, Solver.Status> verdicts = new HashMap<>();
    private final Map<Position, Move> next = new HashMap<>();
    private Search search;
    private Position position; // the one being looked into

    public Guide(Function<Position, Search> solver) {
        this.solver = solver;
    }

    boolean isWorking() {
        return search != null;
    }

    /** Whether a position can be won, or null if that isn't known yet. */
    Solver.Status verdict(Position position) {
        return verdicts.get(position);
    }

    /** The next move of a solution that passes through a position, or null if not known. */
    Move nextMove(Position position) {
        return next.get(position);
    }

    /** Starts solving a position, instead of any other, unless it is known. */
    void lookInto(Position wanted) {
        if (search != null && wanted.equals(position)) {
            return;
        }
        stop();
        if (!verdicts.containsKey(wanted)) {
            position = wanted;
            search = solver.apply(wanted);
        }
    }

    /** Takes in the solver's answer if it has one. */
    void update() {
        Solver.Result result = search == null ? null : search.poll();
        if (result == null) {
            return;
        }
        Position at = position;
        verdicts.put(at, result.status());
        for (Move move : result.moves()) {
            next.put(at, move);
            at = at.apply(move);
            verdicts.put(at, Solver.Status.SOLVED);
        }
        stop();
    }

    void stop() {
        if (search != null) {
            search.cancel();
        }
        search = null;
        position = null;
    }
}
