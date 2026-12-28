package com.stockpulse.watchlist.controller;

import com.stockpulse.auth.security.TokenClaims;
import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.watchlist.dto.WatchlistNoteRequest;
import com.stockpulse.watchlist.dto.WatchlistRequest;
import com.stockpulse.watchlist.dto.WatchlistResponse;
import com.stockpulse.watchlist.dto.WatchlistStockRequest;
import com.stockpulse.watchlist.dto.WatchlistSummaryResponse;
import com.stockpulse.watchlist.service.WatchlistService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/watchlists")
@Tag(name = "Watchlists", description = "The signed-in user's own lists of stocks")
public class WatchlistController {

    private final WatchlistService watchlistService;

    public WatchlistController(WatchlistService watchlistService) {
        this.watchlistService = watchlistService;
    }

    @GetMapping
    @Operation(summary = "The user's watchlists by name",
            description = "With a symbol, each list also says whether it holds that stock.")
    public ApiResponse<List<WatchlistSummaryResponse>> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "NSE") Exchange exchange,
            @RequestParam(required = false) String symbol) {
        return ApiResponse.ok(watchlistService.list(TokenClaims.userId(jwt), exchange, symbol));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a watchlist")
    public ApiResponse<WatchlistResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                 @Valid @RequestBody WatchlistRequest request) {
        return ApiResponse.ok(watchlistService.create(TokenClaims.userId(jwt), request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "A watchlist with the latest quote and research score of its stocks")
    public ApiResponse<WatchlistResponse> get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return ApiResponse.ok(watchlistService.get(TokenClaims.userId(jwt), id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Rename a watchlist or change its description")
    public ApiResponse<WatchlistResponse> update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                                 @Valid @RequestBody WatchlistRequest request) {
        return ApiResponse.ok(watchlistService.update(TokenClaims.userId(jwt), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a watchlist")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        watchlistService.delete(TokenClaims.userId(jwt), id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/{id}/stocks")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a stock to a watchlist")
    public ApiResponse<WatchlistResponse> addStock(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                                   @RequestParam(defaultValue = "NSE") Exchange exchange,
                                                   @Valid @RequestBody WatchlistStockRequest request) {
        return ApiResponse.ok(watchlistService.addStock(TokenClaims.userId(jwt), id, exchange, request));
    }

    @PutMapping("/{id}/stocks/{symbol}")
    @Operation(summary = "Change the note of a stock on a watchlist")
    public ApiResponse<WatchlistResponse> updateNote(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                                     @PathVariable String symbol,
                                                     @RequestParam(defaultValue = "NSE") Exchange exchange,
                                                     @Valid @RequestBody WatchlistNoteRequest request) {
        return ApiResponse.ok(
                watchlistService.updateNote(TokenClaims.userId(jwt), id, exchange, symbol, request.note()));
    }

    @DeleteMapping("/{id}/stocks/{symbol}")
    @Operation(summary = "Take a stock off a watchlist")
    public ApiResponse<WatchlistResponse> removeStock(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                                      @PathVariable String symbol,
                                                      @RequestParam(defaultValue = "NSE") Exchange exchange) {
        return ApiResponse.ok(watchlistService.removeStock(TokenClaims.userId(jwt), id, exchange, symbol));
    }
}
