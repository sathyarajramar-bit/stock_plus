package com.stockpulse.dashboard.config;

import com.stockpulse.common.cache.CacheProperties;
import com.stockpulse.common.cache.CacheSpec;
import com.stockpulse.dashboard.dto.DashboardResponse;
import com.stockpulse.dashboard.service.DashboardService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DashboardCacheConfig {

    @Bean
    CacheSpec dashboardCache(CacheProperties properties) {
        return new CacheSpec(DashboardService.CACHE, DashboardResponse.class, properties.dashboardTtl());
    }
}
