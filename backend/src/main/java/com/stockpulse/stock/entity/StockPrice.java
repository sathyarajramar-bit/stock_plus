package com.stockpulse.stock.entity;

import com.stockpulse.common.audit.AuditableEntity;
import com.stockpulse.common.market.Candle;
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
 * One stored candle. The application only reads this entity; rows are written
 * in bulk by the market data sync, which bypasses Hibernate for speed.
 */
@Entity
@Immutable
@Table(name = "stock_prices")
public class StockPrice extends AuditableEntity {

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

    @Column(name = "open_price", nullable = false, precision = 14, scale = 4)
    private BigDecimal open;

    @Column(name = "high_price", nullable = false, precision = 14, scale = 4)
    private BigDecimal high;

    @Column(name = "low_price", nullable = false, precision = 14, scale = 4)
    private BigDecimal low;

    @Column(name = "close_price", nullable = false, precision = 14, scale = 4)
    private BigDecimal close;

    @Column(name = "volume", nullable = false)
    private long volume;

    @Column(name = "data_source", nullable = false, length = 30)
    private String dataSource;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    protected StockPrice() {
    }

    public Candle toCandle() {
        return new Candle(tradeDate, open, high, low, close, volume);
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

    public BigDecimal getOpen() {
        return open;
    }

    public BigDecimal getHigh() {
        return high;
    }

    public BigDecimal getLow() {
        return low;
    }

    public BigDecimal getClose() {
        return close;
    }

    public long getVolume() {
        return volume;
    }

    public String getDataSource() {
        return dataSource;
    }

    public Instant getFetchedAt() {
        return fetchedAt;
    }
}
