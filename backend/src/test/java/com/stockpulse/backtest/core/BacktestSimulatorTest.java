package com.stockpulse.backtest.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockpulse.backtest.core.BacktestSimulator.Bar;
import com.stockpulse.backtest.core.BacktestSimulator.EquityPoint;
import com.stockpulse.backtest.core.BacktestSimulator.Result;
import com.stockpulse.backtest.core.BacktestSimulator.Signal;
import com.stockpulse.backtest.core.BacktestSimulator.Trade;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BacktestSimulatorTest {

    private static final LocalDate DAY = LocalDate.of(2026, 3, 2);

    /** 100,000 in one position, 10% stop, 20% target, five days at most, no costs. */
    private static BacktestSettings settings(String stop, String target, int days) {
        return new BacktestSettings(new BigDecimal("100000"), 1, stop == null ? null : new BigDecimal(stop),
                target == null ? null : new BigDecimal(target), days, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO);
    }

    @Test
    void aSignalIsBoughtAtTheNextOpenNotOnItsOwnDay() {
        // The signal day closes at 100; the next day opens at 104.
        List<Bar> bars = List.of(bar(0, 99, 101, 98, 100), bar(1, 104, 106, 103, 105), bar(2, 105, 107, 104, 106));

        Result result = BacktestSimulator.run(settings(null, null, 2), Map.of("AAA", bars),
                List.of(new Signal("AAA", day(0), null)));

        Trade trade = result.trades().get(0);
        assertThat(trade.signalDate()).isEqualTo(day(0));
        assertThat(trade.entryDate()).isEqualTo(day(1));
        assertThat(trade.entryPrice()).isEqualByComparingTo("104");
        assertThat(trade.quantity()).isEqualTo(961);     // 100,000 / 104, whole shares
        assertThat(trade.exitDate()).isEqualTo(day(2));   // the second day held
        assertThat(trade.exitPrice()).isEqualByComparingTo("106");
        assertThat(trade.exitReason()).isEqualTo(ExitReason.TIME);
        assertThat(trade.holdingDays()).isEqualTo(2);
        assertThat(trade.netPnl()).isEqualByComparingTo("1922.00");
    }

    @Test
    void aSignalOnTheLastDayCannotBeActedOn() {
        List<Bar> bars = List.of(bar(0, 100, 101, 99, 100), bar(1, 100, 101, 99, 100));

        Result result = BacktestSimulator.run(settings(null, null, 5), Map.of("AAA", bars),
                List.of(new Signal("AAA", day(1), null)));

        assertThat(result.trades()).isEmpty();
        assertThat(result.signals()).isZero();
        assertThat(result.equityCurve()).extracting(EquityPoint::equity)
                .allSatisfy(equity -> assertThat(equity).isEqualByComparingTo("100000"));
    }

    @Test
    void theStopIsHitWhenTheLowReachesIt() {
        List<Bar> bars = List.of(bar(0, 100, 100, 100, 100), bar(1, 100, 102, 99, 101), bar(2, 101, 101, 89, 95),
                bar(3, 95, 96, 94, 95));

        Trade trade = BacktestSimulator.run(settings("10", "20", 5), Map.of("AAA", bars),
                List.of(new Signal("AAA", day(0), null))).trades().get(0);

        assertThat(trade.exitReason()).isEqualTo(ExitReason.STOP_LOSS);
        assertThat(trade.exitDate()).isEqualTo(day(2));
        assertThat(trade.exitPrice()).isEqualByComparingTo("90");
        assertThat(trade.netPnl()).isEqualByComparingTo("-10000.00");
        assertThat(trade.returnPercent()).isEqualByComparingTo("-10.00");
    }

    @Test
    void aGapBelowTheStopIsSoldAtTheWorseOpeningPrice() {
        List<Bar> bars = List.of(bar(0, 100, 100, 100, 100), bar(1, 100, 101, 99, 100), bar(2, 80, 82, 78, 81));

        Trade trade = BacktestSimulator.run(settings("10", "20", 5), Map.of("AAA", bars),
                List.of(new Signal("AAA", day(0), null))).trades().get(0);

        assertThat(trade.exitReason()).isEqualTo(ExitReason.STOP_LOSS);
        assertThat(trade.exitPrice()).isEqualByComparingTo("80");
        assertThat(trade.netPnl()).isEqualByComparingTo("-20000.00");
    }

    @Test
    void theTargetIsHitWhenTheHighReachesItAndAGapAboveSellsAtTheOpen() {
        List<Bar> reached = List.of(bar(0, 100, 100, 100, 100), bar(1, 100, 101, 99, 100), bar(2, 101, 125, 100, 110));
        Trade atTarget = BacktestSimulator.run(settings("10", "20", 5), Map.of("AAA", reached),
                List.of(new Signal("AAA", day(0), null))).trades().get(0);
        assertThat(atTarget.exitReason()).isEqualTo(ExitReason.TARGET);
        assertThat(atTarget.exitPrice()).isEqualByComparingTo("120");

        List<Bar> gap = List.of(bar(0, 100, 100, 100, 100), bar(1, 100, 101, 99, 100), bar(2, 130, 135, 128, 131));
        Trade atOpen = BacktestSimulator.run(settings("10", "20", 5), Map.of("AAA", gap),
                List.of(new Signal("AAA", day(0), null))).trades().get(0);
        assertThat(atOpen.exitPrice()).isEqualByComparingTo("130");
    }

    @Test
    void aDayThatReachesBothStopAndTargetCountsAsTheStop() {
        List<Bar> bars = List.of(bar(0, 100, 100, 100, 100), bar(1, 100, 125, 85, 110));

        Trade trade = BacktestSimulator.run(settings("10", "20", 5), Map.of("AAA", bars),
                List.of(new Signal("AAA", day(0), null))).trades().get(0);

        // Bought and stopped on the same day: the day's range came after the open.
        assertThat(trade.exitReason()).isEqualTo(ExitReason.STOP_LOSS);
        assertThat(trade.entryDate()).isEqualTo(trade.exitDate());
        assertThat(trade.holdingDays()).isEqualTo(1);
    }

    @Test
    void costsAndSlippageMakeEveryFillWorse() {
        BacktestSettings settings = new BacktestSettings(new BigDecimal("100000"), 1, null, null, 1,
                new BigDecimal("0.5"), new BigDecimal("0.5"), new BigDecimal("1"));
        List<Bar> bars = List.of(bar(0, 100, 100, 100, 100), bar(1, 100, 110, 100, 110));

        Trade trade = BacktestSimulator.run(settings, Map.of("AAA", bars), List.of(new Signal("AAA", day(0), null)))
                .trades().get(0);

        assertThat(trade.entryPrice()).isEqualByComparingTo("101");      // 100 + 1%
        assertThat(trade.exitPrice()).isEqualByComparingTo("108.9");     // 110 − 1%
        // 100,000 / (101 × 1.01) = 980.29 → 980 shares: 98,980 + 989.80 costs.
        assertThat(trade.quantity()).isEqualTo(980);
        // Sold for 106,722 with 1,067.22 costs.
        assertThat(trade.grossPnl()).isEqualByComparingTo("7742.00");
        assertThat(trade.costs()).isEqualByComparingTo("2057.02");
        assertThat(trade.netPnl()).isEqualByComparingTo("5684.98");
    }

    @Test
    void slotsLimitThePositionsAndThePriorityDecidesWhoGetsThem() {
        BacktestSettings two = new BacktestSettings(new BigDecimal("100000"), 2, null, null, 3, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);
        List<Bar> flat = List.of(bar(0, 100, 100, 100, 100), bar(1, 100, 100, 100, 100), bar(2, 100, 100, 100, 100),
                bar(3, 100, 100, 100, 100));
        List<Signal> signals = List.of(new Signal("AAA", day(0), new BigDecimal("50")),
                new Signal("BBB", day(0), new BigDecimal("80")), new Signal("CCC", day(0), new BigDecimal("70")),
                // Already held on the next day: not bought again.
                new Signal("BBB", day(1), new BigDecimal("90")));

        Result result = BacktestSimulator.run(two, Map.of("AAA", flat, "BBB", flat, "CCC", flat), signals);

        assertThat(result.trades()).extracting(Trade::symbol).containsExactlyInAnyOrder("BBB", "CCC");
        assertThat(result.trades()).extracting(Trade::quantity).containsOnly(500L);   // half the capital each
        assertThat(result.signals()).isEqualTo(4);
        assertThat(result.signalsNotTaken()).isEqualTo(2);
    }

    @Test
    void aSlotFreedTodayIsAvailableTomorrow() {
        List<Bar> flat = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            flat.add(bar(i, 100, 100, 100, 100));
        }
        // AAA is bought on day 1 and sold at the close of day 2. BBB's signals of day 1 and day 2
        // would be bought on day 2 (slot still taken in the morning) and day 3 (free).
        Result result = BacktestSimulator.run(settings(null, null, 2), Map.of("AAA", flat, "BBB", flat),
                List.of(new Signal("AAA", day(0), null), new Signal("BBB", day(1), null),
                        new Signal("BBB", day(2), null)));

        assertThat(result.trades()).extracting(Trade::symbol, Trade::entryDate)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("AAA", day(1)),
                        org.assertj.core.groups.Tuple.tuple("BBB", day(3)));
        assertThat(result.signalsNotTaken()).isEqualTo(1);
    }

    @Test
    void anOpenPositionIsValuedAtItsLastCloseWhenThePeriodEnds() {
        List<Bar> bars = List.of(bar(0, 100, 100, 100, 100), bar(1, 100, 104, 99, 103), bar(2, 103, 108, 102, 107));

        Result result = BacktestSimulator.run(settings(null, null, 30), Map.of("AAA", bars),
                List.of(new Signal("AAA", day(0), null)));

        Trade trade = result.trades().get(0);
        assertThat(trade.exitReason()).isEqualTo(ExitReason.END_OF_DATA);
        assertThat(trade.exitPrice()).isEqualByComparingTo("107");
        assertThat(result.equityCurve()).extracting(EquityPoint::equity).usingComparatorForType(
                BigDecimal::compareTo, BigDecimal.class)
                .containsExactly(new BigDecimal("100000"), new BigDecimal("103000"), new BigDecimal("107000"));
    }

    @Test
    void theEquityCurveMarksOpenPositionsToTheClose() {
        List<Bar> bars = List.of(bar(0, 100, 100, 100, 100), bar(1, 100, 100, 95, 96), bar(2, 96, 99, 96, 98),
                bar(3, 98, 98, 98, 98));

        Result result = BacktestSimulator.run(settings(null, null, 2), Map.of("AAA", bars),
                List.of(new Signal("AAA", day(0), null)));

        assertThat(result.equityCurve()).extracting(EquityPoint::date).containsExactly(day(0), day(1), day(2), day(3));
        assertThat(result.equityCurve().get(1).equity()).isEqualByComparingTo("96000");
        assertThat(result.equityCurve().get(2).equity()).isEqualByComparingTo("98000");
        assertThat(result.equityCurve().get(3).equity()).isEqualByComparingTo("98000");
    }

    @Test
    void aShareThatCostsMoreThanTheBudgetIsNotBought() {
        List<Bar> dear = List.of(bar(0, 200000, 200000, 200000, 200000), bar(1, 200000, 200000, 200000, 200000));

        Result result = BacktestSimulator.run(settings(null, null, 2), Map.of("AAA", dear),
                List.of(new Signal("AAA", day(0), null)));

        assertThat(result.trades()).isEmpty();
        assertThat(result.signalsNotTaken()).isEqualTo(1);
    }

    @Test
    void settingsAreChecked() {
        assertThatThrownBy(() -> settings("100", null, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> settings(null, "0", 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> settings(null, null, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BacktestSettings(BigDecimal.ZERO, 1, null, null, 1, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
    }

    private static LocalDate day(int offset) {
        return DAY.plusDays(offset);
    }

    private static Bar bar(int offset, double open, double high, double low, double close) {
        return new Bar(day(offset), BigDecimal.valueOf(open), BigDecimal.valueOf(high), BigDecimal.valueOf(low),
                BigDecimal.valueOf(close));
    }
}
