package dev.ishaan.test_orchestration_platform;

public interface Notifier {
    void notifyRunIngested(Long runId, String pipelineName);
}
