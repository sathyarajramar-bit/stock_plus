package com.stockpulse.watchlist.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WatchlistRequest(
        @NotBlank(message = "Give the watchlist a name.")
        @Size(max = 100, message = "The name can have at most 100 characters.") String name,
        @Size(max = 500, message = "The description can have at most 500 characters.") String description) {
}
