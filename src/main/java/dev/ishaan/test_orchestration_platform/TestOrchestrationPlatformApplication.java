package dev.ishaan.test_orchestration_platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;   // NEW (Day 69)

@EnableCaching
@EnableAsync                                                     // switches on @Async for the whole app
@EnableScheduling                                                // NEW (Day 69): switches on @Scheduled for the whole app
@SpringBootApplication
public class TestOrchestrationPlatformApplication {

    public static void main(String[] args) {
       SpringApplication.run(TestOrchestrationPlatformApplication.class, args);
    }

}
