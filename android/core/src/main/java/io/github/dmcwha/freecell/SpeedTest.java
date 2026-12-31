package io.github.dmcwha.freecell;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/** Times the solver, so that the phone and the desktop can be compared. */
public final class SpeedTest {
    private SpeedTest() {}

    /** Deals 1-1000, then the hardest of deals 1-6000. Deal 2172 fills the solver's limit. */
    public static final List<Integer> DEALS = IntStream.concat(
            IntStream.rangeClosed(1, 1000), IntStream.of(4951, 4864, 4374, 2172))
            .boxed().toList();

    public record Timing(int deal, Solver.Status status, int positions, long millis) {}

    /** Peak memory includes anything not yet garbage collected, so it is an upper bound. */
    public record Report(List<Timing> timings, long peakBytes, long maxBytes) {
        @Override
        public String toString() {
            List<Timing> sorted = timings.stream()
                    .sorted(Comparator.comparingLong(Timing::millis)).toList();
            StringBuilder text = new StringBuilder();
            text.append(timings.size()).append(" deals\n");
            text.append("Median: ").append(within(sorted, 50)).append(" ms\n");
            text.append("99% within: ").append(within(sorted, 99)).append(" ms\n");
            text.append("Memory: ").append(peakBytes >> 20).append(" of ")
                    .append(maxBytes >> 20).append(" MB\n\nSlowest\n");
            for (int i = sorted.size() - 1; i >= Math.max(0, sorted.size() - 5); i--) {
                Timing each = sorted.get(i);
                text.append("Deal ").append(each.deal).append(": ").append(each.millis)
                        .append(" ms, ").append(each.positions).append(" positions, ")
                        .append(each.status).append('\n');
            }
            return text.toString();
        }

        private static long within(List<Timing> sorted, int percent) {
            return sorted.get((sorted.size() * percent + 99) / 100 - 1).millis;
        }
    }

    /** Solves each deal in turn. Progress is given the number done so far. */
    public static Report run(
            List<Integer> deals, IntConsumer progress, BooleanSupplier cancelled) {
        Runtime runtime = Runtime.getRuntime();
        long[] peak = {0};
        BooleanSupplier check = () -> { // the solver calls this often
            peak[0] = Math.max(peak[0], runtime.totalMemory() - runtime.freeMemory());
            return cancelled.getAsBoolean();
        };
        List<Timing> timings = new ArrayList<>();
        for (int deal : deals) {
            if (check.getAsBoolean()) {
                throw new CancellationException();
            }
            Solver.Result result = new Solver().cancelledWhen(check).solve(Deals.deal(deal));
            timings.add(new Timing(deal, result.status(), result.positions(), result.millis()));
            progress.accept(timings.size());
        }
        return new Report(List.copyOf(timings), peak[0], runtime.maxMemory());
    }

    public static void main(String[] args) {
        System.out.print(run(DEALS, done -> {}, () -> false));
    }
}
