package com.stockpulse.screener.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PriceFieldsTest {

    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 1, 1);

    @Test
    void theDaysOwnFiguresComeFromItsCandle() {
        List<Candle> candles = List.of(candle(0, "100", "104", "98", "102", 5_000),
                candle(1, "102", "108", "101", "105.06", 7_500));

        Map<ScreenField, BigDecimal> values = PriceFields.at(candles, 1);

        assertThat(values.get(ScreenField.OPEN)).isEqualByComparingTo("102");
        assertThat(values.get(ScreenField.HIGH)).isEqualByComparingTo("108");
        assertThat(values.get(ScreenField.LOW)).isEqualByComparingTo("101");
        assertThat(values.get(ScreenField.CLOSE)).isEqualByComparingTo("105.06");
        assertThat(values.get(ScreenField.VOLUME)).isEqualByComparingTo("7500");
        // (105.06 - 102) / 102 = 3 %
        assertThat(values.get(ScreenField.CHANGE_PERCENT)).isEqualByComparingTo("3.00");
    }

    @Test
    void theFirstDayHasNoChange() {
        assertThat(PriceFields.at(List.of(candle(0, "100", "104", "98", "102", 5_000)), 0))
                .doesNotContainKey(ScreenField.CHANGE_PERCENT);
    }

    /** The level a close can cross is set by the days before it, not by the day itself. */
    @Test
    void aWindowCoversTheDaysBeforeTheDayAndNotTheDayItself() {
        List<Candle> candles = new ArrayList<>();
        for (int i = 0; i < 22; i++) {
            candles.add(candle(i, "100", "110", "90", "100", 1_000));
        }
        // Day 1 holds the highest high and the lowest low of the window of day 21, which is days 1..20.
        candles.set(1, candle(1, "100", "125", "80", "100", 1_000));
        // Day 0 lies before that window, and day 21 is the day itself: neither may count.
        candles.set(0, candle(0, "100", "150", "50", "100", 1_000));
        candles.set(21, candle(21, "100", "140", "60", "135", 1_000));

        Map<ScreenField, BigDecimal> values = PriceFields.at(candles, 21);

        assertThat(values.get(ScreenField.HIGHEST_HIGH_20)).isEqualByComparingTo("125");
        assertThat(values.get(ScreenField.LOWEST_LOW_20)).isEqualByComparingTo("80");
        // One day earlier the window is days 0..19 and so includes day 0.
        assertThat(PriceFields.at(candles, 20).get(ScreenField.HIGHEST_HIGH_20)).isEqualByComparingTo("150");
        assertThat(PriceFields.at(candles, 20).get(ScreenField.LOWEST_LOW_20)).isEqualByComparingTo("50");
    }

    @Test
    void aWindowIsLeftOutUntilEnoughEarlierDaysExist() {
        List<Candle> candles = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            candles.add(candle(i, "100", "110", "90", "100", 1_000));
        }

        assertThat(PriceFields.at(candles, 19)).doesNotContainKey(ScreenField.HIGHEST_HIGH_20);
        assertThat(PriceFields.at(candles, 20)).containsKey(ScreenField.HIGHEST_HIGH_20)
                .doesNotContainKey(ScreenField.HIGHEST_HIGH_50);
        assertThat(PriceFields.at(candles, 50)).containsKeys(ScreenField.HIGHEST_HIGH_50, ScreenField.LOWEST_LOW_50)
                .doesNotContainKeys(ScreenField.HIGHEST_HIGH_250, ScreenField.LOWEST_LOW_250);
    }

    @Test
    void laterDaysNeverChangeTheValuesOfADay() {
        Random random = new Random(7);
        List<Candle> candles = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            int low = 80 + random.nextInt(40);
            int high = low + 1 + random.nextInt(20);
            candles.add(candle(i, String.valueOf(low), String.valueOf(high), String.valueOf(low),
                    String.valueOf(low + random.nextInt(high - low + 1)), 1_000 + random.nextInt(9_000)));
        }

        for (int day : new int[] {0, 1, 20, 21, 77, 250, 251, 299}) {
            assertThat(PriceFields.at(candles, day)).as("day %d", day)
                    .isEqualTo(PriceFields.at(candles.subList(0, day + 1), day));
        }
        assertThat(PriceFields.at(candles, 299)).containsKey(ScreenField.HIGHEST_HIGH_250);
    }

    @Test
    void theLongestWindowOfSomeFieldsIsFound() {
        assertThat(PriceFields.longestWindow(List.of(ScreenField.CLOSE, ScreenField.RSI_14))).isZero();
        assertThat(PriceFields.longestWindow(List.of(ScreenField.CLOSE, ScreenField.HIGHEST_HIGH_20,
                ScreenField.LOWEST_LOW_250, ScreenField.HIGHEST_HIGH_50))).isEqualTo(250);
    }

    private static Candle candle(int day, String open, String high, String low, String close, long volume) {
        return new Candle(FIRST_DAY.plusDays(day), new BigDecimal(open), new BigDecimal(high), new BigDecimal(low),
                new BigDecimal(close), volume);
    }
}
