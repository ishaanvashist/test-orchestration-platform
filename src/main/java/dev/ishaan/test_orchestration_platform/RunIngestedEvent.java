package dev.ishaan.test_orchestration_platform;

// Day 76 (Observer): the "message on the bell".
// It only carries facts about what happened. It does no work itself.
// TestRunService announces it; any listener that cares reacts to it.
public record RunIngestedEvent(Long runId, String pipelineName) {
}
