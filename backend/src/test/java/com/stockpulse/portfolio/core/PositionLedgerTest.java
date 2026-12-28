package com.stockpulse.portfolio.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockpulse.portfolio.core.PositionLedger.OversoldException;
import com.stockpulse.portfolio.core.PositionLedger.Position;
import com.stockpulse.portfolio.core.PositionLedger.Trade;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class PositionLedgerTest {

    private static final LocalDate DAY = LocalDate.of(2026, 3, 2);

    @Test
    void noTradesMeanNoPosition() {
        assertThat(PositionLedger.replay(List.of())).isEqualTo(Position.NONE);
    }

    @Test
    void aPurchaseCostsItsAmountPlusItsCharges() {
        Position position = PositionLedger.replay(List.of(buy(0, 10, "100", "20")));

        assertThat(position.quantity()).isEqualTo(10);
        assertThat(position.investedAmount()).isEqualByComparingTo("1020.00");
        assertThat(position.averageCost()).isEqualByComparingTo("102.0000");
        assertThat(position.realizedPnl()).isEqualByComparingTo("0");
        assertThat(position.chargesPaid()).isEqualByComparingTo("20.00");
    }

    @Test
    void purchasesAtDifferentPricesGiveTheWeightedAverageCost() {
        // 10 × 100 + 30 × 120 = 4600 for 40 shares
        Position position = PositionLedger.replay(List.of(buy(0, 10, "100", "0"), buy(1, 30, "120", "0")));

        assertThat(position.quantity()).isEqualTo(40);
        assertThat(position.averageCost()).isEqualByComparingTo("115.0000");
        assertThat(position.investedAmount()).isEqualByComparingTo("4600.00");
    }

    @Test
    void aSaleRealisesTheDifferenceToTheAverageCostAfterCharges() {
        // Average cost 115. Selling 10 at 130: received 1300 − 15 charges, cost 1150 → profit 135.
        Position position = PositionLedger.replay(List.of(buy(0, 10, "100", "0"), buy(1, 30, "120", "0"),
                sell(2, 10, "130", "15")));

        assertThat(position.quantity()).isEqualTo(30);
        assertThat(position.realizedPnl()).isEqualByComparingTo("135.00");
        assertThat(position.investedAmount()).isEqualByComparingTo("3450.00");
        assertThat(position.averageCost()).isEqualByComparingTo("115.0000");
        assertThat(position.chargesPaid()).isEqualByComparingTo("15.00");
    }

    @Test
    void aSaleBelowCostRealisesALoss() {
        Position position = PositionLedger.replay(List.of(buy(0, 10, "100", "10"), sell(1, 4, "90", "5")));

        // Cost per share 101. Received 360 − 5, cost 404 → loss 49.
        assertThat(position.realizedPnl()).isEqualByComparingTo("-49.00");
        assertThat(position.quantity()).isEqualTo(6);
        assertThat(position.investedAmount()).isEqualByComparingTo("606.00");
    }

    @Test
    void sellingEverythingLeavesNoCostBehind() {
        // 3 shares for 100.00 in all: the average 33.3333 does not multiply back to 100.
        Position position = PositionLedger.replay(List.of(buy(0, 3, "33.33", "0.01"), sell(1, 1, "40", "0"),
                sell(2, 2, "40", "0")));

        assertThat(position.quantity()).isZero();
        assertThat(position.investedAmount()).isEqualByComparingTo("0");
        assertThat(position.averageCost()).isEqualByComparingTo("0");
        // Received 120, paid 100 in all.
        assertThat(position.realizedPnl()).isEqualByComparingTo("20.00");
    }

    @Test
    void buyingAgainAfterSellingEverythingStartsFromTheNewPrice() {
        Position position = PositionLedger.replay(List.of(buy(0, 10, "100", "0"), sell(1, 10, "110", "0"),
                buy(2, 5, "200", "0")));

        assertThat(position.quantity()).isEqualTo(5);
        assertThat(position.averageCost()).isEqualByComparingTo("200.0000");
        assertThat(position.realizedPnl()).isEqualByComparingTo("100.00");
    }

    @Test
    void sharesThatAreNotHeldCannotBeSold() {
        Trade sale = sell(1, 11, "100", "0");

        assertThatThrownBy(() -> PositionLedger.replay(List.of(buy(0, 10, "100", "0"), sale)))
                .isInstanceOfSatisfying(OversoldException.class, e -> {
                    assertThat(e.sale()).isEqualTo(sale);
                    assertThat(e.held()).isEqualTo(10);
                });
        assertThatThrownBy(() -> PositionLedger.replay(List.of(sell(0, 1, "100", "0"))))
                .isInstanceOf(OversoldException.class);
    }

    @Test
    void theOrderOfTheTradesDecidesWhatCanBeSold() {
        // The same trades are fine when the purchase comes first, and not when the sale does.
        assertThat(PositionLedger.replay(List.of(buy(0, 5, "100", "0"), sell(0, 5, "101", "0"))).quantity())
                .isZero();
        assertThatThrownBy(() -> PositionLedger.replay(List.of(sell(0, 5, "101", "0"), buy(0, 5, "100", "0"))))
                .isInstanceOf(OversoldException.class);
    }

    @Test
    void pricesWithFourDecimalsAreCountedExactly() {
        Position position = PositionLedger.replay(List.of(buy(0, 1000, "12.3456", "0")));

        assertThat(position.investedAmount()).isEqualByComparingTo("12345.60");
        assertThat(position.averageCost()).isEqualByComparingTo("12.3456");
    }

    private static Trade buy(int day, long quantity, String price, String charges) {
        return new Trade(TransactionType.BUY, DAY.plusDays(day), quantity, new BigDecimal(price),
                new BigDecimal(charges));
    }

    private static Trade sell(int day, long quantity, String price, String charges) {
        return new Trade(TransactionType.SELL, DAY.plusDays(day), quantity, new BigDecimal(price),
                new BigDecimal(charges));
    }
}
