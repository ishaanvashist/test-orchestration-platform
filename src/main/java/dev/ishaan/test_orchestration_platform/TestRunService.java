package dev.ishaan.test_orchestration_platform;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class TestRunService {

    private static final Logger logger = LoggerFactory.getLogger(TestRunService.class);

    private final TestRunRepository testRunRepository;
    private final TestCaseRepository testCaseRepository;
    private final TestResultRepository testResultRepository;
    private final CacheEvictionService cacheEvictionService;
    private final NotifierFactory notifierFactory;                  // Day 75: the "counter" that picks a worker by name
    private final String channel;                                   // Day 75: which worker to ask for, e.g. "log" or "slack"

    public TestRunService(TestRunRepository testRunRepository,
                          TestCaseRepository testCaseRepository,
                          TestResultRepository testResultRepository,
                          CacheEvictionService cacheEvictionService,
                          NotifierFactory notifierFactory,                               // Day 75
                          @Value("${notification.channel:log}") String channel) {        // Day 75: setting "notification.channel"; if missing, use "log"
        this.testRunRepository = testRunRepository;
        this.testCaseRepository = testCaseRepository;
        this.testResultRepository = testResultRepository;
        this.cacheEvictionService = cacheEvictionService;
        this.notifierFactory = notifierFactory;
        this.channel = channel;
    }

    @Transactional
    public TestRun ingestTestRun(TestRunRequest request) {

        logger.info("Ingesting test run for pipeline: {}", request.getPipelineName());

        TestRun testRun = new TestRun();
        testRun.setPipelineName(request.getPipelineName());
        testRun.setRanAt(request.getRanAt());
        testRun = testRunRepository.save(testRun);

        List<TestResultRequest> sortedResults = new ArrayList<>(request.getResults());   // copy, so we don't change the caller's list
        sortedResults.sort(Comparator.comparing(TestResultRequest::getTestName));           // same order for every run: alphabetical, so no deadlock
        for (TestResultRequest resultRequest : sortedResults) {

            testCaseRepository.insertIfMissing(resultRequest.getTestName());   // make sure the name exists, never crashes
            TestCase testCase = testCaseRepository.findByName(resultRequest.getTestName())
                    .orElseThrow();                                             // now fetch the one row that exists

            TestResult testResult = new TestResult();
            testResult.setTestRun(testRun);
            testResult.setTestCase(testCase);
            testResult.setPassed(resultRequest.isPassed());
            testResultRepository.save(testResult);

            cacheEvictionService.evictTestHistoryCache(resultRequest.getTestName());
        }

        logger.info("Successfully ingested {} results for run id {}", request.getResults().size(), testRun.getId());

        notifierFactory.get(channel)                                                   // Day 75: ask the factory for the worker by name ("log" by default)
                .notifyRunIngested(testRun.getId(), request.getPipelineName());       // that worker does the job

        return testRun;
    }

    public Page<TestRun> getAllTestRuns(Pageable pageable, String pipelineName) {
        if (pipelineName != null && !pipelineName.isBlank()) {
            return testRunRepository.findByPipelineNameContainingIgnoreCase(pipelineName, pageable);
        }
        return testRunRepository.findAll(pageable);
    }

    public TestRun getTestRunById(Long id) {
        return testRunRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Test run not found with id: " + id));  // now returns a proper 404, not a generic 500
    }

    @Cacheable(value = "testHistory", key = "#testName")
    public TestFlakinessResponse getTestHistory(String testName) {

        logger.info("Fetching test history from DATABASE for: {}", testName);

        TestCase testCase = testCaseRepository.findByName(testName)
                .orElseThrow(() -> new ResourceNotFoundException("Test not found with name: " + testName));  // now returns a proper 404, not a generic 500

        List<TestResult> history = testResultRepository.findByTestCaseIdWithRun(testCase.getId());

        int totalRuns = history.size();
        long passedRuns = history.stream().filter(TestResult::isPassed).count();
        double passRate = totalRuns == 0 ? 0.0 : (passedRuns * 100.0) / totalRuns;

        TestFlakinessResponse response = new TestFlakinessResponse();
        response.setTestName(testName);
        response.setTotalRuns(totalRuns);
        response.setPassedRuns((int) passedRuns);
        response.setPassRate(passRate);
        response.setHistory(history);

        return response;
    }


}