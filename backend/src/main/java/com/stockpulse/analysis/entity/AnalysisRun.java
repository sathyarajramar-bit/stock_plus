package com.stockpulse.analysis.entity;

import com.stockpulse.common.audit.AuditableEntity;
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

/** One execution of the daily analysis and what it achieved. */
@Entity
@Table(name = "analysis_runs")
public class AnalysisRun extends AuditableEntity {

    private static final int MAX_ERROR_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "trade_date")
    private LocalDate tradeDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false, updatable = false, length = 20)
    private AnalysisTrigger trigger;

    @Column(name = "triggered_by", nullable = false, updatable = false, length = 100)
    private String triggeredBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AnalysisStatus status;

    @Column(name = "strategies_total", nullable = false)
    private int strategiesTotal;

    @Column(name = "strategies_succeeded", nullable = false)
    private int strategiesSucceeded;

    @Column(name = "stocks_analysed", nullable = false)
    private int stocksAnalysed;

    @Column(name = "stocks_selected", nullable = false)
    private int stocksSelected;

    @Column(name = "rows_inserted", nullable = false)
    private int rowsInserted;

    @Column(name = "rows_updated", nullable = false)
    private int rowsUpdated;

    @Column(name = "rows_unchanged", nullable = false)
    private int rowsUnchanged;

    @Column(name = "error_message", length = MAX_ERROR_LENGTH)
    private String errorMessage;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected AnalysisRun() {
        // for JPA
    }

    public AnalysisRun(AnalysisTrigger trigger, String triggeredBy, Instant startedAt) {
        this.trigger = trigger;
        this.triggeredBy = triggeredBy;
        this.startedAt = startedAt;
        this.status = AnalysisStatus.RUNNING;
    }

    /**
     * @param stocksAnalysed stocks with a candle on the analysed day
     * @param stocksSelected watchlist entries over all strategies
     */
    public record Totals(int strategiesTotal, int strategiesSucceeded, int stocksAnalysed, int stocksSelected,
                         int rowsInserted, int rowsUpdated, int rowsUnchanged) {
    }

    public void complete(LocalDate tradeDate, Totals totals, String errors, Instant finishedAt) {
        this.tradeDate = tradeDate;
        this.strategiesTotal = totals.strategiesTotal();
        this.strategiesSucceeded = totals.strategiesSucceeded();
        this.stocksAnalysed = totals.stocksAnalysed();
        this.stocksSelected = totals.stocksSelected();
        this.rowsInserted = totals.rowsInserted();
        this.rowsUpdated = totals.rowsUpdated();
        this.rowsUnchanged = totals.rowsUnchanged();
        this.errorMessage = truncate(errors);
        this.finishedAt = finishedAt;
        if (totals.strategiesSucceeded() == 0) {
            this.status = AnalysisStatus.FAILED;
        } else {
            this.status = totals.strategiesSucceeded() == totals.strategiesTotal()
                    ? AnalysisStatus.SUCCESS
                    : AnalysisStatus.PARTIAL;
        }
    }

    public void fail(String error, Instant finishedAt) {
        this.status = AnalysisStatus.FAILED;
        this.errorMessage = truncate(error);
        this.finishedAt = finishedAt;
    }

    private static String truncate(String text) {
        return text != null && text.length() > MAX_ERROR_LENGTH ? text.substring(0, MAX_ERROR_LENGTH) : text;
    }

    public Long getId() {
        return id;
    }

    public LocalDate getTradeDate() {
        return tradeDate;
    }

    public AnalysisTrigger getTrigger() {
        return trigger;
    }

    public String getTriggeredBy() {
        return triggeredBy;
    }

    public AnalysisStatus getStatus() {
        return status;
    }

    public int getStrategiesTotal() {
        return strategiesTotal;
    }

    public int getStrategiesSucceeded() {
        return strategiesSucceeded;
    }

    public int getStocksAnalysed() {
        return stocksAnalysed;
    }

    public int getStocksSelected() {
        return stocksSelected;
    }

    public int getRowsInserted() {
        return rowsInserted;
    }

    public int getRowsUpdated() {
        return rowsUpdated;
    }

    public int getRowsUnchanged() {
        return rowsUnchanged;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }
}
