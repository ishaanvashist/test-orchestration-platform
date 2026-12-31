package dev.ishaan.test_orchestration_platform;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

// Day 75 (Factory): a second worker for the Notifier job.
// It only PRETENDS to post to Slack: it writes a log line saying what it would send.
// A real version would need a Slack webhook URL and an HTTP call.
@Service("slack")                                                          // Spring knows this worker by the name "slack"
public class SlackNotifier implements Notifier {                          // wears the same "Notifier" badge

    private static final Logger logger = LoggerFactory.getLogger(SlackNotifier.class);

    @Override                                                              // this is the method Notifier promised
    @Async                                                                 // run in the background, like the log worker
    public void notifyRunIngested(Long runId, String pipelineName) {
        logger.info("SLACK (pretend) would post: run {} ({}) ingested, on thread {}",
                runId, pipelineName, Thread.currentThread().getName());
    }
}
