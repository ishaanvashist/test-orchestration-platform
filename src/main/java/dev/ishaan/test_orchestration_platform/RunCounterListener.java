package dev.ishaan.test_orchestration_platform;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;

// Day 76 (Observer) experiment: a SECOND listener for the same event.
// It only counts runs. TestRunService does not know this class exists.
@Component                                                                 // Spring creates it at startup and finds the @EventListener
public class RunCounterListener {

    private static final Logger logger = LoggerFactory.getLogger(RunCounterListener.class);

    private final AtomicInteger runsSeen = new AtomicInteger(0);           // safe counter for many threads (Day 65)

    @EventListener                                                         // "Spring, call me too when a RunIngestedEvent is announced"
    public void onRunIngested(RunIngestedEvent event) {
        int total = runsSeen.incrementAndGet();
        logger.info("RUNS SEEN: {} (latest: run {} from {})",
                total, event.runId(), event.pipelineName());
    }
}
