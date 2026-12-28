package com.stockpulse.indicator.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StandardIndicatorsTest {

    private static final int DAYS = 260;

    private final List<Candle> candles = IndicatorFixtures.wanderingCandles(DAYS);

    @Test
    void givesOneSnapshotPerCandleInTheSameOrder() {
        List<IndicatorSnapshot> snapshots = StandardIndicators.calculate(candles);

        assertThat(snapshots).hasSize(DAYS);
        assertThat(snapshots).extracting(IndicatorSnapshot::date)
                .containsExactlyElementsOf(candles.stream().map(Candle::date).toList());
    }

    @Test
    void eachIndicatorStartsOnceItsHistoryIsLongEnough() {
        List<IndicatorSnapshot> snapshots = StandardIndicators.calculate(candles);

        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::sma20).toList(), 19);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::sma50).toList(), 49);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::sma200).toList(), 199);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::ema20).toList(), 19);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::ema50).toList(), 49);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::rsi14).toList(), 14);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::macd).toList(), 25);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::macdSignal).toList(), 33);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::macdHistogram).toList(), 33);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::bollingerUpper).toList(), 19);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::bollingerMiddle).toList(), 19);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::bollingerLower).toList(), 19);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::atr14).toList(), 14);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::stochasticK).toList(), 15);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::stochasticD).toList(), 17);
        assertFirstValueAt(snapshots.stream().map(IndicatorSnapshot::averageVolume20).toList(), 19);
    }

    /**
     * No look-ahead: what is known on a day must not change when later days are
     * added. Backtests rely on this.
     */
    @Test
    void aDaysValuesDoNotDependOnLaterDays() {
        List<IndicatorSnapshot> full = StandardIndicators.calculate(candles);

        for (int days : new int[] {1, 20, 34, 150, 200, 259}) {
            List<IndicatorSnapshot> shorter = StandardIndicators.calculate(candles.subList(0, days));

            assertThat(shorter).as("history cut after %d days", days).isEqualTo(full.subList(0, days));
        }
    }

    @Test
    void valuesAreConsistentWithEachOther() {
        IndicatorSnapshot last = StandardIndicators.calculate(candles).get(DAYS - 1);

        assertThat(last.bollingerMiddle()).isEqualTo(last.sma20());
        assertThat(last.bollingerUpper()).isGreaterThan(last.bollingerMiddle());
        assertThat(last.bollingerLower()).isLessThan(last.bollingerMiddle());
        assertThat(last.macdHistogram().subtract(last.macd().subtract(last.macdSignal())).abs())
                .isLessThanOrEqualTo(new BigDecimal("0.0001"));
        assertThat(last.averageVolume20()).isBetween(new BigDecimal("100000"), new BigDecimal("150000"));
    }

    @Test
    void allValuesHaveFourDecimals() {
        IndicatorSnapshot last = StandardIndicators.calculate(candles).get(DAYS - 1);

        assertThat(List.of(last.sma20(), last.sma200(), last.ema50(), last.rsi14(), last.macd(), last.macdSignal(),
                last.bollingerUpper(), last.atr14(), last.stochasticK(), last.stochasticD(), last.averageVolume20()))
                .allSatisfy(value -> assertThat(value.scale()).isEqualTo(4));
    }

    @Test
    void anEmptyHistoryGivesNoSnapshots() {
        assertThat(StandardIndicators.calculate(List.of())).isEmpty();
    }

    @Test
    void candlesOutOfOrderOrRepeatedAreRejected() {
        List<Candle> reversed = new ArrayList<>(candles.subList(0, 3));
        java.util.Collections.reverse(reversed);
        List<Candle> repeated = List.of(candles.get(0), candles.get(0));

        assertThatThrownBy(() -> StandardIndicators.calculate(reversed)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StandardIndicators.calculate(repeated)).isInstanceOf(IllegalArgumentException.class);
    }

    private static void assertFirstValueAt(List<BigDecimal> series, int index) {
        assertThat(series.subList(0, index)).containsOnlyNulls();
        assertThat(series.subList(index, series.size())).doesNotContainNull();
    }
}
