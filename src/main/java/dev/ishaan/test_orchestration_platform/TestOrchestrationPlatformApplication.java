package dev.ishaan.test_orchestration_platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;    // NEW

@EnableCaching
@EnableAsync                                                     // NEW: switches on @Async for the whole app
@SpringBootApplication
public class TestOrchestrationPlatformApplication {

	public static void main(String[] args) {
		SpringApplication.run(TestOrchestrationPlatformApplication.class, args);
	}

}