package dev.ishaan.test_orchestration_platform;

import org.springframework.stereotype.Component;

import java.util.Map;

// Day 75 (Factory): the ONE place that picks which Notifier worker to use.
// It does not send anything itself. It only hands back the right worker for a name.
@Component                                                                 // Spring creates one of these at startup
public class NotifierFactory {

    private final Map<String, Notifier> notifiersByName;                   // e.g. "log" -> NotificationService, "slack" -> SlackNotifier

    // Spring fills this map automatically with EVERY Notifier it knows,
    // using each one's name tag (@Service("log"), @Service("slack")) as the key.
    public NotifierFactory(Map<String, Notifier> notifiersByName) {
        this.notifiersByName = notifiersByName;
    }

    public Notifier get(String name) {
        Notifier notifier = notifiersByName.get(name);                     // look up the worker by its name tag
        if (notifier == null) {                                            // unknown name: fail loudly, never guess
            throw new IllegalArgumentException(
                    "No notifier called '" + name + "'. Available: " + notifiersByName.keySet());
        }
        return notifier;
    }
}
