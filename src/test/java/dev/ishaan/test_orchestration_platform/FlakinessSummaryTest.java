package dev.ishaan.test_orchestration_platform;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest                                                      // starts the real app, same as the other tests
@Testcontainers                                                      // real, disposable Postgres and Redis
class FlakinessSummaryTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("testdb")
            .withUsername("testuser")
            .withPassword("testpass");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    private TestRunService testRunService;                           // to put some real results in the database

    @Autowired
    private FlakinessSummaryService summaryService;                  // the noticeboard we're testing

    @Test
    void summaryIsCorrect_andReadersNeverSeeAHalfUpdatedBoard() throws Exception {
        String flaky = "flaky_" + System.nanoTime();
        String stable = "stable_" + System.nanoTime();

        // --- Part 1: are the numbers right? ---
        ingest(flaky, true);                                         // flaky: pass, pass, pass, fail = 75%
        ingest(flaky, true);
        ingest(flaky, true);
        ingest(flaky, false);
        ingest(stable, true);                                        // stable: pass, pass = 100%
        ingest(stable, true);

        summaryService.refresh();                                    // build the board once, by hand (no waiting 5 minutes)

        FlakinessSummaryService.TestFlakiness f = summaryService.getFlakiness(flaky);
        FlakinessSummaryService.TestFlakiness s = summaryService.getFlakiness(stable);
        assertNotNull(f, "flaky test missing from the board");
        assertNotNull(s, "stable test missing from the board");
        System.out.println("FLAKY:  " + f.passedRuns() + "/" + f.totalRuns() + " = " + f.passRate() + "%");
        System.out.println("STABLE: " + s.passedRuns() + "/" + s.totalRuns() + " = " + s.passRate() + "%");
        assertEquals(4, f.totalRuns());
        assertEquals(3, f.passedRuns());
        assertEquals(75.0, f.passRate(), 0.001);
        assertEquals(100.0, s.passRate(), 0.001);

        // --- Part 2: readers and the builder at the same time ---
        int readers = 8;
        AtomicBoolean stop = new AtomicBoolean(false);               // the "stop" flag for the readers (Day 64 idea)
        AtomicLong boardsRead = new AtomicLong(0);                   // how many whole boards readers looked at
        AtomicLong mixedBoards = new AtomicLong(0);                  // boards with scores from different refreshes (must stay 0)
        Set<Long> refreshNumbersSeen = ConcurrentHashMap.newKeySet();// which boards readers saw (Day 65 collection)

        ExecutorService pool = Executors.newFixedThreadPool(readers);
        for (int i = 0; i < readers; i++) {
            pool.submit(() -> {
                while (!stop.get()) {
                    FlakinessSummaryService.Snapshot board = summaryService.getSnapshot();   // grab one whole board
                    for (FlakinessSummaryService.TestFlakiness score : board.byTestName().values()) {
                        if (score.refreshNumber() != board.refreshNumber()) {
                            mixedBoards.incrementAndGet();           // a score from a different board: a mix!
                            break;
                        }
                    }
                    refreshNumbersSeen.add(board.refreshNumber());
                    boardsRead.incrementAndGet();
                }
            });
        }

        int refreshes = 20;
        for (int i = 0; i < refreshes; i++) {
            summaryService.refresh();                                // swap in a new board while readers are reading
        }

        stop.set(true);
        pool.shutdown();
        pool.awaitTermination(10, TimeUnit.SECONDS);

        System.out.println("BOARDS READ:           " + boardsRead.get());
        System.out.println("DIFFERENT BOARDS SEEN: " + refreshNumbersSeen.size());
        System.out.println("HALF-UPDATED BOARDS:   " + mixedBoards.get());

        assertEquals(0, mixedBoards.get(), "A reader saw a half-updated board");
        assertTrue(refreshNumbersSeen.size() > 1, "Readers never saw a swap, so the test didn't overlap");
    }

    private void ingest(String testName, boolean passed) {
        TestResultRequest result = new TestResultRequest();
        result.setTestName(testName);
        result.setPassed(passed);

        TestRunRequest request = new TestRunRequest();
        request.setPipelineName("flakiness-pipeline");
        request.setRanAt(LocalDateTime.now().minusMinutes(1));
        request.setResults(List.of(result));
        testRunService.ingestTestRun(request);
    }
}
