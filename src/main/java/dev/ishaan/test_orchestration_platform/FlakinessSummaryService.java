package dev.ishaan.test_orchestration_platform;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

// Day 69 capstone: a flakiness "noticeboard" rebuilt on a timer.
// The timer thread builds a brand-new board in the back room, then swaps it onto the wall in one step.
// Request threads only ever read a whole board: never a half-updated mix.
@Service
public class FlakinessSummaryService {

    private static final Logger logger = LoggerFactory.getLogger(FlakinessSummaryService.class);

    // One test's score on the board. refreshNumber says which board it belongs to.
    public record TestFlakiness(String testName, int totalRuns, int passedRuns, double passRate, long refreshNumber) {}

    // One whole board: every score on it has the same refreshNumber.
    public record Snapshot(long refreshNumber, Instant builtAt, Map<String, TestFlakiness> byTestName) {}

    private final TestResultRepository testResultRepository;
    private final TransactionTemplate readOnlyTx;                     // lets the timer read the database safely, outside a web request

    private final AtomicLong refreshCounter = new AtomicLong(0);      // Day 65: a counter many threads could touch safely

    // Day 64: volatile, so every request thread sees the new board as soon as it's swapped in.
    // It's never changed in place: only replaced by a whole new board.
    private volatile Snapshot current = new Snapshot(0, Instant.EPOCH, Map.of());

    public FlakinessSummaryService(TestResultRepository testResultRepository,
                                   PlatformTransactionManager transactionManager) {
        this.testResultRepository = testResultRepository;
        this.readOnlyTx = new TransactionTemplate(transactionManager);
        this.readOnlyTx.setReadOnly(true);
    }

    // The alarm clock: every 5 minutes (first run 5 minutes after start-up).
    // Needs @EnableScheduling on the main app class, or this is silently never called.
    @Scheduled(fixedRate = 300_000, initialDelay = 300_000)
    public void scheduledRefresh() {
        refresh();
    }

    // Build a new board in the back room, then swap it in.
    // synchronized: only one builder at a time (Day 61), so two refreshes can't swap boards out of order.
    public synchronized void refresh() {
        long number = refreshCounter.incrementAndGet();

        // 1. Back room: count runs and passes per test name. Nobody else can see this map.
        Map<String, int[]> counts = readOnlyTx.execute(status -> {
            Map<String, int[]> c = new HashMap<>();
            for (TestResult result : testResultRepository.findAll()) {
                String name = result.getTestCase().getName();
                int[] totals = c.computeIfAbsent(name, k -> new int[2]);   // [0] = total runs, [1] = passed runs
                totals[0]++;
                if (result.isPassed()) {
                    totals[1]++;
                }
            }
            return c;
        });

        // 2. Still in the back room: turn the counts into finished scores.
        Map<String, TestFlakiness> board = new HashMap<>();
        for (Map.Entry<String, int[]> e : counts.entrySet()) {
            int total = e.getValue()[0];
            int passed = e.getValue()[1];
            double passRate = total == 0 ? 0.0 : (passed * 100.0) / total;
            board.put(e.getKey(), new TestFlakiness(e.getKey(), total, passed, passRate, number));
        }

        // 3. The swap: one single step. Readers see the whole old board or the whole new one, never a mix.
        //    The old board becomes unreachable, so the garbage collector cleans it up (Day 67).
        current = new Snapshot(number, Instant.now(), Collections.unmodifiableMap(board));

        logger.info("Flakiness summary #{} built with {} tests on thread {}",
                number, board.size(), Thread.currentThread().getName());
    }

    // Request threads: grab the whole board once, then read from it.
    public Snapshot getSnapshot() {
        return current;
    }

    // Convenience for one test. Returns null if the test isn't on the current board yet.
    public TestFlakiness getFlakiness(String testName) {
        return current.byTestName().get(testName);
    }
}
