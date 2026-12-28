package com.stockpulse.indicator.entity;

import com.stockpulse.common.audit.AuditableEntity;
import com.stockpulse.common.market.Timeframe;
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
 * The stored standard indicators of a stock on one trading day. Read-only here:
 * rows are written in bulk by {@code TechnicalIndicatorWriter}.
 */
@Entity
@Immutable
@Table(name = "technical_indicators")
public class TechnicalIndicator extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stock_id", nullable = false)
    private Long stockId;

    @Enumerated(EnumType.STRING)
    @Column(name = "timeframe", nullable = false, length = 10)
    private Timeframe timeframe;

    @Column(name = "trade_date", nullable = false)
    private LocalDate tradeDate;

    @Column(name = "sma_20", precision = 18, scale = 4)
    private BigDecimal sma20;

    @Column(name = "sma_50", precision = 18, scale = 4)
    private BigDecimal sma50;

    @Column(name = "sma_200", precision = 18, scale = 4)
    private BigDecimal sma200;

    @Column(name = "ema_20", precision = 18, scale = 4)
    private BigDecimal ema20;

    @Column(name = "ema_50", precision = 18, scale = 4)
    private BigDecimal ema50;

    @Column(name = "rsi_14", precision = 8, scale = 4)
    private BigDecimal rsi14;

    @Column(name = "macd", precision = 18, scale = 4)
    private BigDecimal macd;

    @Column(name = "macd_signal", precision = 18, scale = 4)
    private BigDecimal macdSignal;

    @Column(name = "macd_histogram", precision = 18, scale = 4)
    private BigDecimal macdHistogram;

    @Column(name = "bollinger_upper", precision = 18, scale = 4)
    private BigDecimal bollingerUpper;

    @Column(name = "bollinger_middle", precision = 18, scale = 4)
    private BigDecimal bollingerMiddle;

    @Column(name = "bollinger_lower", precision = 18, scale = 4)
    private BigDecimal bollingerLower;

    @Column(name = "atr_14", precision = 18, scale = 4)
    private BigDecimal atr14;

    @Column(name = "stochastic_k", precision = 8, scale = 4)
    private BigDecimal stochasticK;

    @Column(name = "stochastic_d", precision = 8, scale = 4)
    private BigDecimal stochasticD;

    @Column(name = "avg_volume_20", precision = 24, scale = 4)
    private BigDecimal averageVolume20;

    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    protected TechnicalIndicator() {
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

    public LocalDate getTradeDate() {
        return tradeDate;
    }

    public BigDecimal getSma20() {
        return sma20;
    }

    public BigDecimal getSma50() {
        return sma50;
    }

    public BigDecimal getSma200() {
        return sma200;
    }

    public BigDecimal getEma20() {
        return ema20;
    }

    public BigDecimal getEma50() {
        return ema50;
    }

    public BigDecimal getRsi14() {
        return rsi14;
    }

    public BigDecimal getMacd() {
        return macd;
    }

    public BigDecimal getMacdSignal() {
        return macdSignal;
    }

    public BigDecimal getMacdHistogram() {
        return macdHistogram;
    }

    public BigDecimal getBollingerUpper() {
        return bollingerUpper;
    }

    public BigDecimal getBollingerMiddle() {
        return bollingerMiddle;
    }

    public BigDecimal getBollingerLower() {
        return bollingerLower;
    }

    public BigDecimal getAtr14() {
        return atr14;
    }

    public BigDecimal getStochasticK() {
        return stochasticK;
    }

    public BigDecimal getStochasticD() {
        return stochasticD;
    }

    public BigDecimal getAverageVolume20() {
        return averageVolume20;
    }

    public Instant getCalculatedAt() {
        return calculatedAt;
    }
}
