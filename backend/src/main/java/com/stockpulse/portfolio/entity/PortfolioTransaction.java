package com.stockpulse.portfolio.entity;

import com.stockpulse.common.audit.AuditableEntity;
import com.stockpulse.portfolio.core.PositionLedger.Trade;
import com.stockpulse.portfolio.core.TransactionType;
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

/** A purchase or sale the user recorded. It is never changed: a mistake is deleted and entered again. */
@Entity
@Table(name = "portfolio_transactions")
public class PortfolioTransaction extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "portfolio_id", nullable = false, updatable = false)
    private Long portfolioId;

    @Column(name = "stock_id", nullable = false, updatable = false)
    private Long stockId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 10)
    private TransactionType type;

    @Column(name = "trade_date", nullable = false, updatable = false)
    private LocalDate tradeDate;

    @Column(name = "quantity", nullable = false, updatable = false)
    private long quantity;

    @Column(name = "price", nullable = false, updatable = false, precision = 18, scale = 4)
    private BigDecimal price;

    @Column(name = "charges", nullable = false, updatable = false, precision = 18, scale = 2)
    private BigDecimal charges;

    @Column(name = "note", updatable = false, length = 500)
    private String note;

    protected PortfolioTransaction() {
        // for JPA
    }

    public PortfolioTransaction(Long portfolioId, Long stockId, TransactionType type, LocalDate tradeDate,
                                long quantity, BigDecimal price, BigDecimal charges, String note) {
        this.portfolioId = portfolioId;
        this.stockId = stockId;
        this.type = type;
        this.tradeDate = tradeDate;
        this.quantity = quantity;
        this.price = price;
        this.charges = charges;
        this.note = note;
    }

    public Trade toTrade() {
        return new Trade(type, tradeDate, quantity, price, charges);
    }

    public Long getId() {
        return id;
    }

    public Long getPortfolioId() {
        return portfolioId;
    }

    public Long getStockId() {
        return stockId;
    }

    public TransactionType getType() {
        return type;
    }

    public LocalDate getTradeDate() {
        return tradeDate;
    }

    public long getQuantity() {
        return quantity;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public BigDecimal getCharges() {
        return charges;
    }

    public String getNote() {
        return note;
    }
}
