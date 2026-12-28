package com.stockpulse.live.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A message the server sends over the events WebSocket.
 *
 * @param type      READY once the connection is authenticated; DATA_UPDATED when stored data changed
 * @param source    DATA_UPDATED: what finished, MARKET_DATA_SYNC or ANALYSIS
 * @param tradeDate DATA_UPDATED after an analysis: the analysed trading day
 * @param at        when the server sent the message
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LiveEvent(String type, String source, LocalDate tradeDate, Instant at) {

    public static final String READY = "READY";
    public static final String DATA_UPDATED = "DATA_UPDATED";

    public static LiveEvent ready(Instant at) {
        return new LiveEvent(READY, null, null, at);
    }

    public static LiveEvent dataUpdated(String source, LocalDate tradeDate, Instant at) {
        return new LiveEvent(DATA_UPDATED, source, tradeDate, at);
    }
}
