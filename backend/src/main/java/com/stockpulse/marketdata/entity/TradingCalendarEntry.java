package com.stockpulse.marketdata.entity;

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
import java.time.LocalDate;

/**
 * An exception to "the market trades Monday to Friday": a holiday, or a
 * special trading session on a weekend.
 */
@Entity
@Table(name = "trading_calendar")
public class TradingCalendarEntry extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "exchange", nullable = false, updatable = false, length = 10)
    private Exchange exchange;

    @Column(name = "calendar_date", nullable = false, updatable = false)
    private LocalDate date;

    @Column(name = "trading_day", nullable = false)
    private boolean tradingDay;

    @Column(name = "description", nullable = false, length = 200)
    private String description;

    protected TradingCalendarEntry() {
    }

    public TradingCalendarEntry(Exchange exchange, LocalDate date, boolean tradingDay, String description) {
        this.exchange = exchange;
        this.date = date;
        update(tradingDay, description);
    }

    public void update(boolean tradingDay, String description) {
        this.tradingDay = tradingDay;
        this.description = description.strip();
    }

    public Long getId() {
        return id;
    }

    public Exchange getExchange() {
        return exchange;
    }

    public LocalDate getDate() {
        return date;
    }

    public boolean isTradingDay() {
        return tradingDay;
    }

    public String getDescription() {
        return description;
    }
}
