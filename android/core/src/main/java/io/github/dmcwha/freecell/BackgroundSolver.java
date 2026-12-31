package io.github.dmcwha.freecell;

import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;

/** Solves positions on another thread, one at a time, as each search can need a lot of memory. */
public final class BackgroundSolver {
    private static final Solver.Result FAILED = new Solver.Result(
            Solver.Status.GAVE_UP, java.util.List.of(), 0, 0);

    private final ExecutorService thread = Executors.newSingleThreadExecutor(work -> {
        Thread solver = new Thread(work, "solver");
        solver.setDaemon(true);
        return solver;
    });
    private final BiFunction<Position, BooleanSupplier, Solver.Result> solve;

    public BackgroundSolver() {
        this((position, cancelled) -> new Solver().cancelledWhen(cancelled).solve(position));
    }

    BackgroundSolver(BiFunction<Position, BooleanSupplier, Solver.Result> solve) {
        this.solve = solve;
    }

    /** Begins once any earlier search has finished, so cancel that first. */
    public Guide.Search start(Position position) {
        Search search = new Search();
        thread.execute(() -> {
            if (!search.cancelled) {
                search.result = answer(position, search);
            }
        });
        return search;
    }

    private Solver.Result answer(Position position, Search search) {
        try {
            return solve.apply(position, () -> search.cancelled);
        } catch (CancellationException e) {
            return null;
        } catch (OutOfMemoryError | RuntimeException e) {
            return FAILED; // the game can go on without an answer
        }
    }

    private static final class Search implements Guide.Search {
        private volatile boolean cancelled;
        private volatile Solver.Result result;

        @Override
        public Solver.Result poll() {
            return cancelled ? null : result;
        }

        @Override
        public void cancel() {
            cancelled = true;
        }
    }
}
