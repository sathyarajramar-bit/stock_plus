package com.stockpulse.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class AsyncConfig {

    public static final String MARKET_DATA_SYNC_EXECUTOR = "marketDataSyncExecutor";

    /**
     * One thread: syncs never run side by side. On shutdown a running sync is given
     * a moment to finish its current stock; whatever is cut off is closed as failed
     * at the next start and simply continued by the next run.
     */
    @Bean(MARKET_DATA_SYNC_EXECUTOR)
    public TaskExecutor marketDataSyncExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(1);
        executor.setThreadNamePrefix("market-data-sync-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        return executor;
    }
}
