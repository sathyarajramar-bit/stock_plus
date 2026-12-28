package com.stockpulse.analysis.entity;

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

/**
 * What the analysis found for one stock under one strategy on one trading day.
 * Read-only here: rows are written by {@code StockAnalysisWriter}.
 */
@Entity
@Immutable
@Table(name = "stock_analysis")
public class StockAnalysis extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stock_id", nullable = false)
    private Long stockId;

    @Column(name = "strategy_id", nullable = false)
    private Long strategyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "timeframe", nullable = false, length = 10)
    private Timeframe timeframe;

    @Column(name = "trade_date", nullable = false)
    private LocalDate tradeDate;

    @Column(name = "run_id")
    private Long runId;

    @Column(name = "close_price", nullable = false, precision = 18, scale = 4)
    private BigDecimal closePrice;

    @Column(name = "score", precision = 5, scale = 2)
    private BigDecimal score;

    @Enumerated(EnumType.STRING)
    @Column(name = "classification", length = 30)
    private Classification classification;

    @Column(name = "conditions_met", nullable = false)
    private boolean conditionsMet;

    @Column(name = "missing_data", nullable = false)
    private boolean missingData;

    @Column(name = "score_met", nullable = false)
    private boolean scoreMet;

    @Column(name = "selected", nullable = false)
    private boolean selected;

    @Column(name = "watchlist_rank")
    private Integer watchlistRank;

    /** A JSON array of sentences. */
    @Column(name = "reasons", nullable = false, columnDefinition = "text")
    private String reasons;

    @Column(name = "analysed_at", nullable = false)
    private Instant analysedAt;

    protected StockAnalysis() {
        // for JPA
    }

    public Long getId() {
        return id;
    }

    public Long getStockId() {
        return stockId;
    }

    public Long getStrategyId() {
        return strategyId;
    }

    public Timeframe getTimeframe() {
        return timeframe;
    }

    public LocalDate getTradeDate() {
        return tradeDate;
    }

    public Long getRunId() {
        return runId;
    }

    public BigDecimal getClosePrice() {
        return closePrice;
    }

    public BigDecimal getScore() {
        return score;
    }

    public Classification getClassification() {
        return classification;
    }

    public boolean isConditionsMet() {
        return conditionsMet;
    }

    public boolean isMissingData() {
        return missingData;
    }

    public boolean isScoreMet() {
        return scoreMet;
    }

    public boolean isSelected() {
        return selected;
    }

    public Integer getWatchlistRank() {
        return watchlistRank;
    }

    public String getReasons() {
        return reasons;
    }

    public Instant getAnalysedAt() {
        return analysedAt;
    }
}
