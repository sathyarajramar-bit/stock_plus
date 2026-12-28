package com.stockpulse.marketdata.provider.mock;

import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class MockPriceGeneratorTest {

    private static final LocalDate FROM = LocalDate.of(2025, 1, 1);
    private static final LocalDate TO = LocalDate.of(2026, 6, 30);
    private static final BigDecimal TICK = new BigDecimal("0.05");

    private final MockPriceGenerator generator = new MockPriceGenerator();

    @Test
    void sameRequestAlwaysGivesTheSameCandles() {
        assertThat(generator.generate("INFY", FROM, TO)).isEqualTo(new MockPriceGenerator().generate("INFY", FROM, TO));
    }

    @Test
    void aDayHasTheSameCandleWhateverRangeItIsRequestedIn() {
        List<Candle> whole = generator.generate("INFY", FROM, TO);
        List<Candle> tail = generator.generate("INFY", LocalDate.of(2026, 6, 1), TO);
        List<Candle> oneDay = generator.generate("INFY", LocalDate.of(2026, 6, 15), LocalDate.of(2026, 6, 15));

        assertThat(whole).endsWith(tail.toArray(Candle[]::new));
        assertThat(whole).containsAll(oneDay);
        assertThat(oneDay).hasSize(1);
    }

    @Test
    void differentSymbolsGetDifferentPrices() {
        assertThat(generator.generate("INFY", FROM, TO)).isNotEqualTo(generator.generate("TCS", FROM, TO));
    }

    @Test
    void candlesExistForEveryWeekdayAndOnlyForWeekdays() {
        List<Candle> candles = generator.generate("RELIANCE", LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 14));

        assertThat(candles).extracting(Candle::date).containsExactly(
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 2), LocalDate.of(2026, 6, 3), LocalDate.of(2026, 6, 4),
                LocalDate.of(2026, 6, 5), LocalDate.of(2026, 6, 8), LocalDate.of(2026, 6, 9), LocalDate.of(2026, 6, 10),
                LocalDate.of(2026, 6, 11), LocalDate.of(2026, 6, 12));
        assertThat(candles).noneMatch(candle -> candle.date().getDayOfWeek() == DayOfWeek.SATURDAY
                || candle.date().getDayOfWeek() == DayOfWeek.SUNDAY);
    }

    @Test
    void everyCandleIsInternallyConsistent() {
        for (String symbol : List.of("INFY", "M&M", "BAJAJ-AUTO", "SBIN")) {
            for (Candle candle : generator.generate(symbol, MockPriceGenerator.START, TO)) {
                assertThat(candle.low()).as("%s %s low", symbol, candle.date()).isPositive()
                        .isLessThanOrEqualTo(candle.open()).isLessThanOrEqualTo(candle.close());
                assertThat(candle.high()).as("%s %s high", symbol, candle.date())
                        .isGreaterThanOrEqualTo(candle.open()).isGreaterThanOrEqualTo(candle.close());
                assertThat(candle.volume()).isPositive();
            }
        }
    }

    @Test
    void pricesAreMultiplesOfTheTickSize() {
        for (Candle candle : generator.generate("HDFCBANK", FROM, TO)) {
            for (BigDecimal price : List.of(candle.open(), candle.high(), candle.low(), candle.close())) {
                assertThat(price.remainder(TICK)).isEqualByComparingTo(BigDecimal.ZERO);
            }
        }
    }

    @Test
    void closeToCloseMovesStayWithinTheDailyLimit() {
        List<Candle> candles = generator.generate("TATASTEEL", MockPriceGenerator.START, TO);

        for (int i = 1; i < candles.size(); i++) {
            double move = candles.get(i).close().doubleValue() / candles.get(i - 1).close().doubleValue() - 1;
            assertThat(Math.abs(move)).isLessThan(0.16);
        }
    }

    @Test
    void thereIsNoHistoryBeforeTheStartDate() {
        assertThat(generator.generate("INFY", LocalDate.of(2010, 1, 1), LocalDate.of(2015, 12, 31))).isEmpty();
    }

    @Test
    void anInvertedRangeIsEmpty() {
        assertThat(generator.generate("INFY", TO, FROM)).isEmpty();
    }
}
