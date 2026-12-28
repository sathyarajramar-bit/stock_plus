package com.stockpulse.backtest.entity;

import com.stockpulse.backtest.core.BacktestSimulator.Trade;
import com.stockpulse.backtest.core.ExitReason;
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

/** One simulated round trip of a backtest result. Written once, with its result. */
@Entity
@Immutable
@Table(name = "backtest_trades")
public class BacktestTrade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "result_id", nullable = false)
    private Long resultId;

    /** Position among the trades of the result, in the order they were closed, from 1. */
    @Column(name = "sequence", nullable = false)
    private int sequence;

    @Column(name = "stock_id", nullable = false)
    private Long stockId;

    @Column(name = "signal_date", nullable = false)
    private LocalDate signalDate;

    @Column(name = "entry_date", nullable = false)
    private LocalDate entryDate;

    @Column(name = "entry_price", nullable = false, precision = 18, scale = 4)
    private BigDecimal entryPrice;

    @Column(name = "exit_date", nullable = false)
    private LocalDate exitDate;

    @Column(name = "exit_price", nullable = false, precision = 18, scale = 4)
    private BigDecimal exitPrice;

    @Column(name = "quantity", nullable = false)
    private long quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "exit_reason", nullable = false, length = 20)
    private ExitReason exitReason;

    @Column(name = "gross_pnl", nullable = false, precision = 18, scale = 2)
    private BigDecimal grossPnl;

    @Column(name = "costs", nullable = false, precision = 18, scale = 2)
    private BigDecimal costs;

    @Column(name = "net_pnl", nullable = false, precision = 18, scale = 2)
    private BigDecimal netPnl;

    @Column(name = "return_percent", nullable = false, precision = 12, scale = 2)
    private BigDecimal returnPercent;

    @Column(name = "holding_days", nullable = false)
    private int holdingDays;

    protected BacktestTrade() {
        // for JPA
    }

    public BacktestTrade(Long resultId, int sequence, Long stockId, Trade trade) {
        this.resultId = resultId;
        this.sequence = sequence;
        this.stockId = stockId;
        this.signalDate = trade.signalDate();
        this.entryDate = trade.entryDate();
        this.entryPrice = trade.entryPrice();
        this.exitDate = trade.exitDate();
        this.exitPrice = trade.exitPrice();
        this.quantity = trade.quantity();
        this.exitReason = trade.exitReason();
        this.grossPnl = trade.grossPnl();
        this.costs = trade.costs();
        this.netPnl = trade.netPnl();
        this.returnPercent = trade.returnPercent();
        this.holdingDays = trade.holdingDays();
    }

    public Long getId() {
        return id;
    }

    public int getSequence() {
        return sequence;
    }

    public Long getStockId() {
        return stockId;
    }

    public LocalDate getSignalDate() {
        return signalDate;
    }

    public LocalDate getEntryDate() {
        return entryDate;
    }

    public BigDecimal getEntryPrice() {
        return entryPrice;
    }

    public LocalDate getExitDate() {
        return exitDate;
    }

    public BigDecimal getExitPrice() {
        return exitPrice;
    }

    public long getQuantity() {
        return quantity;
    }

    public ExitReason getExitReason() {
        return exitReason;
    }

    public BigDecimal getGrossPnl() {
        return grossPnl;
    }

    public BigDecimal getCosts() {
        return costs;
    }

    public BigDecimal getNetPnl() {
        return netPnl;
    }

    public BigDecimal getReturnPercent() {
        return returnPercent;
    }

    public int getHoldingDays() {
        return holdingDays;
    }
}
