package com.stockpulse.watchlist.entity;

import com.stockpulse.common.audit.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A stock on a watchlist, with the user's note about it. Its creation time is when it was added. */
@Entity
@Table(name = "watchlist_stocks")
public class WatchlistStock extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "watchlist_id", nullable = false, updatable = false)
    private Long watchlistId;

    @Column(name = "stock_id", nullable = false, updatable = false)
    private Long stockId;

    @Column(name = "note", length = 500)
    private String note;

    protected WatchlistStock() {
        // for JPA
    }

    public WatchlistStock(Long watchlistId, Long stockId, String note) {
        this.watchlistId = watchlistId;
        this.stockId = stockId;
        this.note = note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public Long getId() {
        return id;
    }

    public Long getWatchlistId() {
        return watchlistId;
    }

    public Long getStockId() {
        return stockId;
    }

    public String getNote() {
        return note;
    }
}
