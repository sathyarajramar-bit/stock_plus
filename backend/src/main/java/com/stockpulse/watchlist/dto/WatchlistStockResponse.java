package com.stockpulse.watchlist.dto;

import com.stockpulse.scoring.dto.ScoreBrief;
import com.stockpulse.stock.dto.QuoteResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record WatchlistStockResponse(
        String symbol,
        String name,
        String sector,
        String note,
        Instant addedAt,
        @Schema(description = "Latest stored end-of-day quote; absent when the stock has no prices") QuoteResponse quote,
        @Schema(description = "Most recent research score; absent when the stock has none") ScoreBrief score) {
}
