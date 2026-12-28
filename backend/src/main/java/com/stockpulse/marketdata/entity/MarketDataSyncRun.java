package com.stockpulse.marketdata.entity;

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

/** One run of the market data sync and what it achieved. */
@Entity
@Table(name = "market_data_sync_history")
public class MarketDataSyncRun extends AuditableEntity {

    public static final String DAILY_PRICES = "DAILY_PRICES";

    private static final int MAX_ERROR_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "provider", nullable = false, updatable = false, length = 30)
    private String provider;

    @Column(name = "data_type", nullable = false, updatable = false, length = 30)
    private String dataType;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false, updatable = false, length = 20)
    private SyncTrigger trigger;

    @Column(name = "triggered_by", nullable = false, updatable = false, length = 100)
    private String triggeredBy;

    @Column(name = "from_date", updatable = false)
    private LocalDate fromDate;

    @Column(name = "to_date", nullable = false, updatable = false)
    private LocalDate toDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SyncStatus status;

    @Column(name = "stocks_total", nullable = false)
    private int stocksTotal;

    @Column(name = "stocks_succeeded", nullable = false)
    private int stocksSucceeded;

    @Column(name = "stocks_failed", nullable = false)
    private int stocksFailed;

    @Column(name = "rows_inserted", nullable = false)
    private int rowsInserted;

    @Column(name = "rows_updated", nullable = false)
    private int rowsUpdated;

    @Column(name = "rows_rejected", nullable = false)
    private int rowsRejected;

    @Column(name = "rows_missing", nullable = false)
    private int rowsMissing;

    @Column(name = "error_message", length = MAX_ERROR_LENGTH)
    private String errorMessage;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected MarketDataSyncRun() {
    }

    public MarketDataSyncRun(String provider, SyncTrigger trigger, String triggeredBy, LocalDate fromDate,
                             LocalDate toDate, Instant startedAt) {
        this.provider = provider;
        this.dataType = DAILY_PRICES;
        this.trigger = trigger;
        this.triggeredBy = triggeredBy;
        this.fromDate = fromDate;
        this.toDate = toDate;
        this.startedAt = startedAt;
        this.status = SyncStatus.RUNNING;
    }

    /** Records the outcome; the status follows from how many stocks succeeded and failed. */
    public void complete(SyncTotals totals, Instant finishedAt) {
        this.stocksTotal = totals.stocksTotal();
        this.stocksSucceeded = totals.stocksSucceeded();
        this.stocksFailed = totals.stocksFailed();
        this.rowsInserted = totals.rowsInserted();
        this.rowsUpdated = totals.rowsUpdated();
        this.rowsRejected = totals.rowsRejected();
        this.rowsMissing = totals.rowsMissing();
        this.errorMessage = truncate(totals.errorSummary());
        this.finishedAt = finishedAt;
        if (totals.stocksFailed() == 0) {
            this.status = SyncStatus.SUCCESS;
        } else {
            this.status = totals.stocksSucceeded() > 0 ? SyncStatus.PARTIAL : SyncStatus.FAILED;
        }
    }

    /** The run ended before any stock could be processed. */
    public void fail(String message, Instant finishedAt) {
        this.status = SyncStatus.FAILED;
        this.errorMessage = truncate(message);
        this.finishedAt = finishedAt;
    }

    private static String truncate(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        return message.length() <= MAX_ERROR_LENGTH ? message : message.substring(0, MAX_ERROR_LENGTH - 1) + "…";
    }

    /**
     * @param rowsMissing  trading days in the synced ranges without a usable candle
     * @param errorSummary what went wrong, for the administrator; null when nothing did
     */
    public record SyncTotals(int stocksTotal, int stocksSucceeded, int stocksFailed, int rowsInserted,
                             int rowsUpdated, int rowsRejected, int rowsMissing, String errorSummary) {
    }

    public Long getId() {
        return id;
    }

    public String getProvider() {
        return provider;
    }

    public String getDataType() {
        return dataType;
    }

    public SyncTrigger getTrigger() {
        return trigger;
    }

    public String getTriggeredBy() {
        return triggeredBy;
    }

    public LocalDate getFromDate() {
        return fromDate;
    }

    public LocalDate getToDate() {
        return toDate;
    }

    public SyncStatus getStatus() {
        return status;
    }

    public int getStocksTotal() {
        return stocksTotal;
    }

    public int getStocksSucceeded() {
        return stocksSucceeded;
    }

    public int getStocksFailed() {
        return stocksFailed;
    }

    public int getRowsInserted() {
        return rowsInserted;
    }

    public int getRowsUpdated() {
        return rowsUpdated;
    }

    public int getRowsRejected() {
        return rowsRejected;
    }

    public int getRowsMissing() {
        return rowsMissing;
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
