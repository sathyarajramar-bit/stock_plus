package com.stockpulse.analysis.entity;

import com.stockpulse.common.audit.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** What a daily research watchlist is made of: conditions, a lowest score, or both. */
@Entity
@Table(name = "trading_strategies")
public class TradingStrategy extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    /** The conditions as JSON in the screener's format; null when the strategy selects by score alone. */
    @Column(name = "definition", columnDefinition = "text")
    private String definition;

    @Column(name = "min_score")
    private Integer minScore;

    @Column(name = "max_stocks", nullable = false)
    private int maxStocks;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "system_defined", nullable = false, updatable = false)
    private boolean systemDefined;

    protected TradingStrategy() {
        // for JPA
    }

    public TradingStrategy(String name, String description, String definition, Integer minScore, int maxStocks,
                           boolean active) {
        update(name, description, definition, minScore, maxStocks, active);
        this.systemDefined = false;
    }

    public final void update(String name, String description, String definition, Integer minScore, int maxStocks,
                             boolean active) {
        this.name = name;
        this.description = description;
        this.definition = definition;
        this.minScore = minScore;
        this.maxStocks = maxStocks;
        this.active = active;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getDefinition() {
        return definition;
    }

    public Integer getMinScore() {
        return minScore;
    }

    public int getMaxStocks() {
        return maxStocks;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isSystemDefined() {
        return systemDefined;
    }
}
