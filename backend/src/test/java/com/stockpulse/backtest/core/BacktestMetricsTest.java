package com.stockpulse.backtest.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.backtest.core.BacktestSimulator.EquityPoint;
import com.stockpulse.backtest.core.BacktestSimulator.Trade;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BacktestMetricsTest {

    private static final LocalDate DAY = LocalDate.of(2026, 3, 2);
    private static final BigDecimal CAPITAL = new BigDecimal("100000");

    @Test
    void tradesAreCountedAndAveraged() {
        // Wins of 3000 and 1000, losses of 1000 and 500, one trade at zero.
        List<Trade> trades = List.of(trade("3000", 4), trade("-1000", 2), trade("1000", 6), trade("-500", 3),
                trade("0", 5));

        BacktestMetrics metrics = BacktestMetrics.of(trades, List.of(), CAPITAL);

        assertThat(metrics.totalTrades()).isEqualTo(5);
        assertThat(metrics.winningTrades()).isEqualTo(2);
        assertThat(metrics.losingTrades()).isEqualTo(2);
        assertThat(metrics.winRatePercent()).isEqualByComparingTo("40.00");
        assertThat(metrics.netPnl()).isEqualByComparingTo("2500.00");
        assertThat(metrics.averagePnl()).isEqualByComparingTo("500.00");
        assertThat(metrics.averageWin()).isEqualByComparingTo("2000.00");
        assertThat(metrics.averageLoss()).isEqualByComparingTo("-750.00");
        assertThat(metrics.riskReward()).isEqualByComparingTo("2.67");       // 2000 / 750
        assertThat(metrics.profitFactor()).isEqualByComparingTo("2.67");     // 4000 / 1500
        assertThat(metrics.finalEquity()).isEqualByComparingTo("102500.00");
        assertThat(metrics.totalReturnPercent()).isEqualByComparingTo("2.50");
        assertThat(metrics.totalCosts()).isEqualByComparingTo("50.00");      // 10 per trade
        assertThat(metrics.averageHoldingDays()).isEqualByComparingTo("4.0");
    }

    @Test
    void theDrawdownIsTheLargestFallFromAnEarlierHigh() {
        // High of 120,000, then down to 90,000: 30,000 or 25%. The later fall from 130,000 to 117,000 is 10%.
        List<EquityPoint> curve = curve("100000", "120000", "105000", "90000", "130000", "117000", "125000");

        BacktestMetrics metrics = BacktestMetrics.of(List.of(), curve, CAPITAL);

        assertThat(metrics.maxDrawdownPercent()).isEqualByComparingTo("25.00");
        assertThat(metrics.maxDrawdownAmount()).isEqualByComparingTo("30000.00");
    }

    @Test
    void aFallBelowTheStartingCapitalIsADrawdownToo() {
        BacktestMetrics metrics = BacktestMetrics.of(List.of(), curve("97000", "95000", "99000"), CAPITAL);

        assertThat(metrics.maxDrawdownPercent()).isEqualByComparingTo("5.00");
        assertThat(metrics.maxDrawdownAmount()).isEqualByComparingTo("5000.00");
    }

    @Test
    void equityThatOnlyRisesHasNoDrawdown() {
        BacktestMetrics metrics = BacktestMetrics.of(List.of(), curve("100000", "101000", "101000", "105000"), CAPITAL);

        assertThat(metrics.maxDrawdownPercent()).isEqualByComparingTo("0");
        assertThat(metrics.maxDrawdownAmount()).isEqualByComparingTo("0");
    }

    @Test
    void figuresThatCannotBeWorkedOutAreLeftOut() {
        BacktestMetrics none = BacktestMetrics.of(List.of(), List.of(), CAPITAL);
        assertThat(none.totalTrades()).isZero();
        assertThat(none.winRatePercent()).isNull();
        assertThat(none.averagePnl()).isNull();
        assertThat(none.riskReward()).isNull();
        assertThat(none.averageHoldingDays()).isNull();
        assertThat(none.netPnl()).isEqualByComparingTo("0");
        assertThat(none.finalEquity()).isEqualByComparingTo("100000");

        BacktestMetrics onlyWins = BacktestMetrics.of(List.of(trade("500", 2), trade("700", 2)), List.of(), CAPITAL);
        assertThat(onlyWins.winRatePercent()).isEqualByComparingTo("100.00");
        assertThat(onlyWins.averageLoss()).isNull();
        assertThat(onlyWins.riskReward()).isNull();
        assertThat(onlyWins.profitFactor()).isNull();
    }

    private static List<EquityPoint> curve(String... values) {
        List<EquityPoint> points = new ArrayList<>();
        for (int i = 0; i < values.length; i++) {
            points.add(new EquityPoint(DAY.plusDays(i), new BigDecimal(values[i])));
        }
        return points;
    }

    private static Trade trade(String netPnl, int holdingDays) {
        BigDecimal net = new BigDecimal(netPnl);
        return new Trade("AAA", DAY, DAY.plusDays(1), new BigDecimal("100"), DAY.plusDays(holdingDays),
                new BigDecimal("101"), 10, ExitReason.TIME, net.add(BigDecimal.TEN), BigDecimal.TEN, net,
                BigDecimal.ONE, holdingDays);
    }
}
