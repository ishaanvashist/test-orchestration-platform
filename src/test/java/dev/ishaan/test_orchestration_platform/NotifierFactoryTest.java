package dev.ishaan.test_orchestration_platform;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

// Day 75 (Factory): a plain-Java test. No Spring, no Docker, no database.
// We build the map ourselves, the same way Spring builds it at startup:
//   "log"   -> NotificationService
//   "slack" -> SlackNotifier
class NotifierFactoryTest {

    private final NotifierFactory factory = new NotifierFactory(Map.of(
            "log", new NotificationService(),
            "slack", new SlackNotifier()
    ));

    @Test
    void picksTheLogWorkerForLog() {
        Notifier notifier = factory.get("log");
        System.out.println("get(\"log\")   -> " + notifier.getClass().getSimpleName());
        assertInstanceOf(NotificationService.class, notifier);            // "log" must give the log worker
    }

    @Test
    void picksTheSlackWorkerForSlack() {
        Notifier notifier = factory.get("slack");
        System.out.println("get(\"slack\") -> " + notifier.getClass().getSimpleName());
        assertInstanceOf(SlackNotifier.class, notifier);                  // "slack" must give the Slack worker
    }

    @Test
    void failsLoudlyForAnUnknownName() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> factory.get("slak"));                               // a typo must NOT quietly fall back to "log"
        System.out.println("get(\"slak\")  -> ERROR: " + error.getMessage());
    }
}
