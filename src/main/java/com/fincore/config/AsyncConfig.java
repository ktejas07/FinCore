package com.fincore.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Spring configuration enabling asynchronous execution and scheduling with a bounded thread pool.
 *
 * <p><b>Previous Flow:</b> Loaded automatically during Spring Boot startup component scanning
 * from {@code FincoreApplication} ({@code @SpringBootApplication}).
 *
 * <p><b>Current Responsibility:</b> Activates {@code @Async} ({@link EnableAsync}) and
 * {@code @Scheduled} ({@link EnableScheduling}) support, and registers the bounded
 * {@code "notificationExecutor"} {@link ThreadPoolTaskExecutor} (4 core, 10 max, 100 queue,
 * thread prefix {@code "fincore-notif-"}) so bursts of SMTP/Twilio calls cannot exhaust memory
 * or stall HTTP request threads.
 *
 * <p><b>Next Flow:</b> Provides the executor referenced by {@code @Async("notificationExecutor")}
 * on {@code NotificationService#dispatchOtpAsync} and {@code NotificationService#dispatchAlertAsync}.
 */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {

    // Bounded pool prevents unbounded thread creation if external email/SMS providers slow down.
    @Bean(name = "notificationExecutor")
    public Executor notificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(10);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("fincore-notif-");
        executor.initialize();
        return executor;
    }
}
