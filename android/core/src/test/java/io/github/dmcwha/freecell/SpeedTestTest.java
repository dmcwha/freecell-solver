package io.github.dmcwha.freecell;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class SpeedTestTest {
    private static SpeedTest.Timing timing(int deal, long millis) {
        return new SpeedTest.Timing(deal, Solver.Status.SOLVED, 1000, millis);
    }

    @Test
    void timesEachDealInOrderAndReportsProgress() {
        List<Integer> progress = new ArrayList<>();
        SpeedTest.Report report =
                SpeedTest.run(List.of(1, 11982, 2), progress::add, () -> false);
        assertEquals(List.of(1, 11982, 2),
                report.timings().stream().map(SpeedTest.Timing::deal).toList());
        assertEquals(Solver.Status.UNSOLVABLE, report.timings().get(1).status());
        assertTrue(report.timings().get(1).positions() > 0);
        assertTrue(report.peakBytes() > 0);
        assertEquals(List.of(1, 2, 3), progress);
    }

    @Test
    void canBeCancelled() {
        assertThrows(CancellationException.class,
                () -> SpeedTest.run(List.of(1, 2), done -> {}, () -> true));
    }

    @Test
    void summaryGivesTheMedianPercentileAndSlowest() {
        List<SpeedTest.Timing> timings = IntStream.rangeClosed(1, 200)
                .mapToObj(n -> timing(n, 201 - n)).toList();
        String text = new SpeedTest.Report(timings, 50L << 20, 256L << 20).toString();
        assertTrue(text.contains("200 deals"), text);
        assertTrue(text.contains("Median: 100 ms"), text);
        assertTrue(text.contains("99% within: 198 ms"), text);
        assertTrue(text.contains("Memory: 50 of 256 MB"), text);
        assertTrue(text.contains("Deal 1: 200 ms, 1000 positions, SOLVED"), text);
        assertFalse(text.contains("Deal 100:"), text);
    }

    @Test
    void usualDealsIncludeTheHardestKnown() {
        assertTrue(SpeedTest.DEALS.containsAll(List.of(1, 1000, 2172, 4374)));
    }
}
