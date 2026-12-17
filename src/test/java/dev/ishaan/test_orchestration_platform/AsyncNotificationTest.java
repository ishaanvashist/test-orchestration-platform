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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest                                                      // starts the real app, same as ConcurrentIngestTest
@Testcontainers                                                      // lets JUnit manage the containers below
class AsyncNotificationTest {

    @Container                                                       // a real, disposable Postgres
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("testdb")
            .withUsername("testuser")
            .withPassword("testpass");

    @Container                                                       // a real, disposable Redis
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7"))
            .withExposedPorts(6379);

    @DynamicPropertySource                                           // point Spring at these containers
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    private TestRunService testRunService;                           // the ingestion code we want to time

    @Autowired
    private NotificationService notificationService;                 // to check the notification really finished

    @Test
    void ingestShouldNotMakeTheCallerWaitForTheNotification() throws Exception {
        int sentBefore = notificationService.getNotificationsSent(); // how many had finished before this test

        System.out.println("CALLER THREAD: " + Thread.currentThread().getName());   // the thread that plays "the pipeline"

        long start = System.currentTimeMillis();
        testRunService.ingestTestRun(buildRequest());                // the pipeline sends its results...
        long took = System.currentTimeMillis() - start;              // ...and this is how long it had to wait

        System.out.println("INGEST TOOK: " + took + " ms");

        // Wait (up to 5 seconds) for the notification to finish, wherever it ran.
        long deadline = System.currentTimeMillis() + 5000;
        while (notificationService.getNotificationsSent() == sentBefore
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        int sentAfter = notificationService.getNotificationsSent();
        System.out.println("NOTIFICATIONS FINISHED: " + (sentAfter - sentBefore));

        assertEquals(sentBefore + 1, sentAfter, "The notification never finished");     // the work must still happen
        assertTrue(took < 1000, "The caller waited " + took + " ms for a side task");    // but the caller must not wait for it
    }

    private TestRunRequest buildRequest() {
        TestResultRequest result = new TestResultRequest();          // one test outcome
        result.setTestName("async_test_" + System.nanoTime());
        result.setPassed(true);

        TestRunRequest request = new TestRunRequest();               // one pipeline run containing it
        request.setPipelineName("async-pipeline");
        request.setRanAt(LocalDateTime.now().minusMinutes(1));
        request.setResults(List.of(result));
        return request;
    }
}
