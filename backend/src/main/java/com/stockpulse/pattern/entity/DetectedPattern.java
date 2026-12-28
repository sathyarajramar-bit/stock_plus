package com.stockpulse.pattern.entity;

import com.stockpulse.common.audit.AuditableEntity;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.core.PatternDirection;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import org.hibernate.annotations.Immutable;

/**
 * One stored occurrence of a candlestick pattern. Read-only here: rows are
 * written by {@code DetectedPatternWriter}.
 */
@Entity
@Immutable
@Table(name = "detected_patterns")
public class DetectedPattern extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stock_id", nullable = false)
    private Long stockId;

    @Enumerated(EnumType.STRING)
    @Column(name = "timeframe", nullable = false, length = 10)
    private Timeframe timeframe;

    @Enumerated(EnumType.STRING)
    @Column(name = "pattern", nullable = false, length = 40)
    private CandlestickPattern pattern;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 10)
    private PatternDirection direction;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "detected_date", nullable = false)
    private LocalDate detectedDate;

    @Column(name = "explanation", nullable = false, columnDefinition = "text")
    private String explanation;

    @Column(name = "detected_at", nullable = false)
    private Instant detectedAt;

    protected DetectedPattern() {
        // for JPA
    }

    public Long getId() {
        return id;
    }

    public Long getStockId() {
        return stockId;
    }

    public Timeframe getTimeframe() {
        return timeframe;
    }

    public CandlestickPattern getPattern() {
        return pattern;
    }

    public PatternDirection getDirection() {
        return direction;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getDetectedDate() {
        return detectedDate;
    }

    public String getExplanation() {
        return explanation;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }
}
