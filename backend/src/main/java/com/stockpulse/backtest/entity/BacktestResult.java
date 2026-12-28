package com.stockpulse.backtest.entity;

import com.stockpulse.backtest.core.BacktestMetrics;
import com.stockpulse.common.audit.AuditableEntity;
import com.stockpulse.common.market.Exchange;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.hibernate.annotations.Immutable;

/** The record of one backtest run. Written once. */
@Entity
@Immutable
@Table(name = "backtest_results")
public class BacktestResult extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** Null once the strategy was deleted. */
    @Column(name = "strategy_id")
    private Long strategyId;

    @Column(name = "strategy_name", nullable = false, length = 100)
    private String strategyName;

    @Column(name = "entry_rule", nullable = false, columnDefinition = "text")
    private String entryRule;

    @Enumerated(EnumType.STRING)
    @Column(name = "exchange", nullable = false, length = 10)
    private Exchange exchange;

    @Column(name = "from_date", nullable = false)
    private LocalDate fromDate;

    @Column(name = "to_date", nullable = false)
    private LocalDate toDate;

    /** The settings of the run as JSON. */
    @Column(name = "settings", nullable = false, columnDefinition = "text")
    private String settings;

    @Column(name = "stocks_tested", nullable = false)
    private int stocksTested;

    @Column(name = "signals", nullable = false)
    private int signals;

    @Column(name = "signals_not_taken", nullable = false)
    private int signalsNotTaken;

    @Column(name = "total_trades", nullable = false)
    private int totalTrades;

    @Column(name = "winning_trades", nullable = false)
    private int winningTrades;

    @Column(name = "losing_trades", nullable = false)
    private int losingTrades;

    @Column(name = "win_rate_percent", precision = 7, scale = 2)
    private BigDecimal winRatePercent;

    @Column(name = "net_pnl", nullable = false, precision = 18, scale = 2)
    private BigDecimal netPnl;

    @Column(name = "average_pnl", precision = 18, scale = 2)
    private BigDecimal averagePnl;

    @Column(name = "risk_reward", precision = 12, scale = 2)
    private BigDecimal riskReward;

    @Column(name = "max_drawdown_percent", nullable = false, precision = 7, scale = 2)
    private BigDecimal maxDrawdownPercent;

    @Column(name = "total_return_percent", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalReturnPercent;

    @Column(name = "final_equity", nullable = false, precision = 18, scale = 2)
    private BigDecimal finalEquity;

    /** All figures of the run as JSON; the columns above repeat the headline ones for listing. */
    @Column(name = "metrics", nullable = false, columnDefinition = "text")
    private String metrics;

    /** The equity at the close of each day as JSON. */
    @Column(name = "equity_curve", nullable = false, columnDefinition = "text")
    private String equityCurve;

    @Column(name = "sample_data", nullable = false)
    private boolean sampleData;

    protected BacktestResult() {
        // for JPA
    }

    /** What was tested: the strategy as it was, the stocks and the period. */
    public record Subject(Long userId, Long strategyId, String strategyName, String entryRule, Exchange exchange,
                          LocalDate fromDate, LocalDate toDate, int stocksTested, boolean sampleData) {
    }

    public BacktestResult(Subject subject, String settingsJson, int signals, int signalsNotTaken,
                          BacktestMetrics metrics, String metricsJson, String equityCurveJson) {
        this.userId = subject.userId();
        this.strategyId = subject.strategyId();
        this.strategyName = subject.strategyName();
        this.entryRule = subject.entryRule();
        this.exchange = subject.exchange();
        this.fromDate = subject.fromDate();
        this.toDate = subject.toDate();
        this.stocksTested = subject.stocksTested();
        this.sampleData = subject.sampleData();
        this.settings = settingsJson;
        this.signals = signals;
        this.signalsNotTaken = signalsNotTaken;
        this.totalTrades = metrics.totalTrades();
        this.winningTrades = metrics.winningTrades();
        this.losingTrades = metrics.losingTrades();
        this.winRatePercent = metrics.winRatePercent();
        this.netPnl = metrics.netPnl();
        this.averagePnl = metrics.averagePnl();
        this.riskReward = metrics.riskReward();
        this.maxDrawdownPercent = metrics.maxDrawdownPercent();
        this.totalReturnPercent = metrics.totalReturnPercent();
        this.finalEquity = metrics.finalEquity();
        this.metrics = metricsJson;
        this.equityCurve = equityCurveJson;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getStrategyId() {
        return strategyId;
    }

    public String getStrategyName() {
        return strategyName;
    }

    public String getEntryRule() {
        return entryRule;
    }

    public Exchange getExchange() {
        return exchange;
    }

    public LocalDate getFromDate() {
        return fromDate;
    }

    public LocalDate getToDate() {
        return toDate;
    }

    public String getSettings() {
        return settings;
    }

    public int getStocksTested() {
        return stocksTested;
    }

    public int getSignals() {
        return signals;
    }

    public int getSignalsNotTaken() {
        return signalsNotTaken;
    }

    public int getTotalTrades() {
        return totalTrades;
    }

    public int getWinningTrades() {
        return winningTrades;
    }

    public int getLosingTrades() {
        return losingTrades;
    }

    public BigDecimal getWinRatePercent() {
        return winRatePercent;
    }

    public BigDecimal getNetPnl() {
        return netPnl;
    }

    public BigDecimal getMaxDrawdownPercent() {
        return maxDrawdownPercent;
    }

    public BigDecimal getTotalReturnPercent() {
        return totalReturnPercent;
    }

    public String getMetrics() {
        return metrics;
    }

    public String getEquityCurve() {
        return equityCurve;
    }

    public boolean isSampleData() {
        return sampleData;
    }
}
