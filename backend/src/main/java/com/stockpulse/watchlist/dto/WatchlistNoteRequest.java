package com.stockpulse.watchlist.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

public record WatchlistNoteRequest(
        @Schema(description = "The new note; empty or absent removes it")
        @Size(max = 500, message = "The note can have at most 500 characters.") String note) {
}
