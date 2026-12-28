package com.stockpulse.portfolio.controller;

import com.stockpulse.auth.security.TokenClaims;
import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.portfolio.dto.PortfolioRequest;
import com.stockpulse.portfolio.dto.PortfolioResponse;
import com.stockpulse.portfolio.dto.PortfolioSummaryResponse;
import com.stockpulse.portfolio.dto.TransactionRequest;
import com.stockpulse.portfolio.dto.TransactionResponse;
import com.stockpulse.portfolio.service.PortfolioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
@RequestMapping("/api/v1/portfolios")
@Tag(name = "Portfolios", description = "The signed-in user's record of their own trades, valued at the latest "
        + "stored end-of-day prices. Not connected to a broker; not tax advice.")
public class PortfolioController {

    private final PortfolioService portfolioService;

    public PortfolioController(PortfolioService portfolioService) {
        this.portfolioService = portfolioService;
    }

    @GetMapping
    @Operation(summary = "The user's portfolios by name")
    public ApiResponse<List<PortfolioSummaryResponse>> list(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(portfolioService.list(TokenClaims.userId(jwt)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a portfolio")
    public ApiResponse<PortfolioResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                 @Valid @RequestBody PortfolioRequest request) {
        return ApiResponse.ok(portfolioService.create(TokenClaims.userId(jwt), request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "A portfolio: its holdings valued at the latest close, and its totals")
    public ApiResponse<PortfolioResponse> get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return ApiResponse.ok(portfolioService.get(TokenClaims.userId(jwt), id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Rename a portfolio or change its description")
    public ApiResponse<PortfolioResponse> update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                                 @Valid @RequestBody PortfolioRequest request) {
        return ApiResponse.ok(portfolioService.update(TokenClaims.userId(jwt), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a portfolio with its trades")
    public ApiResponse<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        portfolioService.delete(TokenClaims.userId(jwt), id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/{id}/transactions")
    @Operation(summary = "The trades of a portfolio, newest first")
    public ApiResponse<List<TransactionResponse>> transactions(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        return ApiResponse.page(portfolioService.listTransactions(TokenClaims.userId(jwt), id, page, size));
    }

    @PostMapping("/{id}/transactions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record a purchase or a sale",
            description = "Refused with CONFLICT when a sale would exceed the shares held on its day.")
    public ApiResponse<TransactionResponse> addTransaction(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                                           @RequestParam(defaultValue = "NSE") Exchange exchange,
                                                           @Valid @RequestBody TransactionRequest request) {
        return ApiResponse.ok(portfolioService.addTransaction(TokenClaims.userId(jwt), id, exchange, request));
    }

    @DeleteMapping("/{id}/transactions/{transactionId}")
    @Operation(summary = "Remove a trade",
            description = "Refused with CONFLICT when a later sale depends on the shares of this purchase.")
    public ApiResponse<Void> deleteTransaction(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                               @PathVariable Long transactionId) {
        portfolioService.deleteTransaction(TokenClaims.userId(jwt), id, transactionId);
        return ApiResponse.ok(null);
    }
}
