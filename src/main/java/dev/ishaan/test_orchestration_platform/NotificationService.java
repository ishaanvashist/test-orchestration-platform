package dev.ishaan.test_orchestration_platform;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicInteger;

// A side task: tell someone (for example a team's Slack) that a test run was ingested.
// Here it only pretends: it waits 2 seconds, like a slow network call, and writes a log line.
// Nothing is really sent anywhere.
// Day 74 (Strategy): this is the "log" strategy. It keeps the Notifier promise.
// Day 75 (Factory): Spring knows this worker by the name "log".
@Service("log")                                                            // NEW (Day 75): was @Service
public class NotificationService implements Notifier {                    // NEW (Day 74): keeps the Notifier promise

    private static final Logger logger = LoggerFactory.getLogger(NotificationService.class);

    private final AtomicInteger notificationsSent = new AtomicInteger(0);   // how many finished (Day 65: atomic counter)

    @Override                                                              // NEW (Day 74): this is Notifier's method
    @Async                                                                 // run on a background thread; the caller doesn't wait
    public void notifyRunIngested(Long runId, String pipelineName) {
        logger.info("NOTIFY START  run {} ({}) on thread {}",
                runId, pipelineName, Thread.currentThread().getName());    // which thread is doing this work?
        try {
            Thread.sleep(2000);                                            // pretend: a slow 2-second network call
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();                            // keep the "stop" signal if someone interrupts us
            return;
        }
        notificationsSent.incrementAndGet();                               // count it only once it's really done
        logger.info("NOTIFY DONE   run {} on thread {}",
                runId, Thread.currentThread().getName());
    }

    public int getNotificationsSent() {                                    // lets the test check the work really happened
        return notificationsSent.get();
    }
}