package com.stockpulse.stock.entity;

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
import java.util.Locale;
import java.util.Objects;

@Entity
@Table(name = "stocks")
public class Stock extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "exchange", nullable = false, updatable = false, length = 10)
    private Exchange exchange;

    @Column(name = "symbol", nullable = false, updatable = false, length = 30)
    private String symbol;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "isin", length = 12)
    private String isin;

    @Column(name = "sector", length = 100)
    private String sector;

    @Column(name = "series", nullable = false, length = 5)
    private String series;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    protected Stock() {
    }

    public Stock(Exchange exchange, String symbol, String name, String isin, String sector, String series) {
        this.exchange = exchange;
        this.symbol = normalizeSymbol(symbol);
        this.name = name;
        this.isin = isin;
        this.sector = sector;
        this.series = series;
    }

    /** The one form in which a symbol is stored and looked up: trimmed, upper case. */
    public static String normalizeSymbol(String symbol) {
        return symbol.strip().toUpperCase(Locale.ROOT);
    }

    /**
     * Applies the provider's current description of the stock.
     *
     * @return true when anything changed
     */
    public boolean updateListing(String name, String isin, String sector, String series) {
        boolean changed = !active
                || !Objects.equals(this.name, name)
                || !Objects.equals(this.isin, isin)
                || !Objects.equals(this.sector, sector)
                || !Objects.equals(this.series, series);
        this.name = name;
        this.isin = isin;
        this.sector = sector;
        this.series = series;
        this.active = true;
        return changed;
    }

    public void deactivate() {
        this.active = false;
    }

    public Long getId() {
        return id;
    }

    public Exchange getExchange() {
        return exchange;
    }

    public String getSymbol() {
        return symbol;
    }

    public String getName() {
        return name;
    }

    public String getIsin() {
        return isin;
    }

    public String getSector() {
        return sector;
    }

    public String getSeries() {
        return series;
    }

    public boolean isActive() {
        return active;
    }
}
