package com.stockpulse.portfolio.entity;

import com.stockpulse.common.audit.AuditableEntity;
import com.stockpulse.portfolio.core.PositionLedger.Position;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * The position in one stock that a portfolio's transactions add up to. Never edited by hand:
 * it is rewritten from the transactions whenever one of that stock is added or removed.
 */
@Entity
@Table(name = "portfolio_holdings")
public class PortfolioHolding extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "portfolio_id", nullable = false, updatable = false)
    private Long portfolioId;

    @Column(name = "stock_id", nullable = false, updatable = false)
    private Long stockId;

    @Column(name = "quantity", nullable = false)
    private long quantity;

    @Column(name = "average_cost", nullable = false, precision = 18, scale = 4)
    private BigDecimal averageCost;

    @Column(name = "invested_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal investedAmount;

    @Column(name = "realized_pnl", nullable = false, precision = 18, scale = 2)
    private BigDecimal realizedPnl;

    @Column(name = "charges_paid", nullable = false, precision = 18, scale = 2)
    private BigDecimal chargesPaid;

    protected PortfolioHolding() {
        // for JPA
    }

    public PortfolioHolding(Long portfolioId, Long stockId, Position position) {
        this.portfolioId = portfolioId;
        this.stockId = stockId;
        apply(position);
    }

    public final void apply(Position position) {
        this.quantity = position.quantity();
        this.averageCost = position.averageCost();
        this.investedAmount = position.investedAmount();
        this.realizedPnl = position.realizedPnl();
        this.chargesPaid = position.chargesPaid();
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

    public long getQuantity() {
        return quantity;
    }

    public BigDecimal getAverageCost() {
        return averageCost;
    }

    public BigDecimal getInvestedAmount() {
        return investedAmount;
    }

    public BigDecimal getRealizedPnl() {
        return realizedPnl;
    }

    public BigDecimal getChargesPaid() {
        return chargesPaid;
    }
}
