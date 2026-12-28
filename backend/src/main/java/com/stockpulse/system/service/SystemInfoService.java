package com.stockpulse.system.service;

import com.stockpulse.common.config.StockPulseProperties;
import com.stockpulse.system.dto.SystemInfoResponse;
import java.time.Clock;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

@Service
public class SystemInfoService {

    private static final String UNKNOWN_BUILD = "dev";

    private final StockPulseProperties properties;
    private final Flyway flyway;
    private final Clock clock;
    private final String applicationName;
    private final String buildVersion;

    public SystemInfoService(StockPulseProperties properties, Flyway flyway, Clock clock, Environment environment,
                             ObjectProvider<BuildProperties> buildProperties) {
        this.properties = properties;
        this.flyway = flyway;
        this.clock = clock;
        this.applicationName = environment.getProperty("spring.application.name", "stockpulse");
        // Build metadata exists only in a packaged build, not when run from an IDE.
        BuildProperties build = buildProperties.getIfAvailable();
        this.buildVersion = build != null ? build.getVersion() : UNKNOWN_BUILD;
    }

    public SystemInfoResponse getInfo() {
        MigrationInfo current = flyway.info().current();
        String schemaVersion = current != null ? current.getVersion().getVersion() : null;
        StockPulseProperties.MarketData marketData = properties.marketData();
        return new SystemInfoResponse(
                applicationName,
                buildVersion,
                schemaVersion,
                marketData.provider(),
                marketData.isSampleData(),
                properties.market().zone().getId(),
                clock.instant());
    }
}
