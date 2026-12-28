package com.stockpulse.scoring.entity;

import com.stockpulse.common.audit.AuditableEntity;
import com.stockpulse.common.market.Timeframe;
import com.stockpulse.scoring.core.Classification;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.hibernate.annotations.Immutable;

/** The stored score of a stock on one trading day. Read-only here: rows are written by {@code StockScoreWriter}. */
@Entity
@Immutable
@Table(name = "stock_scores")
public class StockScore extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stock_id", nullable = false)
    private Long stockId;

    @Column(name = "profile_id", nullable = false)
    private Long profileId;

    @Enumerated(EnumType.STRING)
    @Column(name = "timeframe", nullable = false, length = 10)
    private Timeframe timeframe;

    @Column(name = "trade_date", nullable = false)
    private LocalDate tradeDate;

    @Column(name = "score", nullable = false, precision = 5, scale = 2)
    private BigDecimal score;

    @Enumerated(EnumType.STRING)
    @Column(name = "classification", nullable = false, length = 30)
    private Classification classification;

    @Column(name = "coverage_percent", nullable = false)
    private int coveragePercent;

    /** The component ratings as JSON. */
    @Column(name = "components", nullable = false, columnDefinition = "text")
    private String components;

    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    protected StockScore() {
        // for JPA
    }

    public Long getId() {
        return id;
    }

    public Long getStockId() {
        return stockId;
    }

    public Long getProfileId() {
        return profileId;
    }

    public Timeframe getTimeframe() {
        return timeframe;
    }

    public LocalDate getTradeDate() {
        return tradeDate;
    }

    public BigDecimal getScore() {
        return score;
    }

    public Classification getClassification() {
        return classification;
    }

    public int getCoveragePercent() {
        return coveragePercent;
    }

    public String getComponents() {
        return components;
    }

    public Instant getCalculatedAt() {
        return calculatedAt;
    }
}
