package dev.ishaan.test_orchestration_platform;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// Day 76 (Observer): a LISTENER. It hears "a run was ingested" and sends the notification.
// TestRunService no longer knows this class exists. It only announces the event.
@Component                                                                 // Spring creates this at startup and finds the @EventListener below
public class NotificationListener {

    private final NotifierFactory notifierFactory;                         // moved here from TestRunService (Day 75)
    private final String channel;                                          // "log" or "slack", from application.properties

    public NotificationListener(NotifierFactory notifierFactory,
                                @Value("${notification.channel:log}") String channel) {
        this.notifierFactory = notifierFactory;
        this.channel = channel;
    }

    @EventListener                                                         // Spring calls this every time a RunIngestedEvent is published
    public void onRunIngested(RunIngestedEvent event) {
        notifierFactory.get(channel)                                       // pick the worker by name (Factory)
                .notifyRunIngested(event.runId(), event.pipelineName());   // that worker does the job (Strategy), in the background (@Async)
    }
}
