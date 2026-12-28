package com.stockpulse.marketdata.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class CandleValidatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 15);
    private static final LocalDate DAY = LocalDate.of(2026, 6, 12);

    private final CandleValidator validator = new CandleValidator();

    @Test
    void acceptsAConsistentCandle() {
        Candle candle = candle(DAY, "100", "105", "98", "103", 1_000);

        CandleValidator.Result result = validator.validate(List.of(candle), TODAY);

        assertThat(result.valid()).containsExactly(candle);
        assertThat(result.rejected()).isEmpty();
    }

    @Test
    void acceptsAFlatCandleAndZeroVolume() {
        assertThat(validator.validate(List.of(candle(DAY, "100", "100", "100", "100", 0)), TODAY).valid()).hasSize(1);
    }

    @Test
    void acceptsACandleDatedOnTheLastAllowedDay() {
        assertThat(validator.validate(List.of(candle(TODAY, "100", "105", "98", "103", 10)), TODAY).valid()).hasSize(1);
    }

    @Test
    void returnsValidCandlesOldestFirst() {
        Candle later = candle(DAY, "100", "105", "98", "103", 1);
        Candle earlier = candle(DAY.minusDays(1), "100", "105", "98", "103", 1);

        assertThat(validator.validate(List.of(later, earlier), TODAY).valid()).containsExactly(earlier, later);
    }

    @Test
    void rejectsHighBelowLow() {
        assertRejected(candle(DAY, "100", "97", "98", "97.5", 1), "high is below low");
    }

    @Test
    void rejectsHighBelowOpenOrClose() {
        assertRejected(candle(DAY, "106", "105", "98", "103", 1), "high is below open or close");
        assertRejected(candle(DAY, "100", "105", "98", "106", 1), "high is below open or close");
    }

    @Test
    void rejectsLowAboveOpenOrClose() {
        assertRejected(candle(DAY, "97", "105", "98", "103", 1), "low is above open or close");
        assertRejected(candle(DAY, "100", "105", "98", "97", 1), "low is above open or close");
    }

    @Test
    void rejectsZeroOrNegativePrices() {
        assertRejected(candle(DAY, "0", "105", "0", "103", 1), "a price is zero or negative");
        assertRejected(candle(DAY, "100", "105", "-1", "103", 1), "a price is zero or negative");
    }

    @Test
    void rejectsNegativeVolume() {
        assertRejected(candle(DAY, "100", "105", "98", "103", -1), "volume is negative");
    }

    @Test
    void rejectsMissingValues() {
        assertRejected(new Candle(null, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, 1),
                "date is missing");
        assertRejected(new Candle(DAY, BigDecimal.ONE, null, BigDecimal.ONE, BigDecimal.ONE, 1), "a price is missing");
        assertThat(validator.validate(Arrays.asList((Candle) null), TODAY).rejected())
                .extracting(CandleValidator.Rejection::reason).containsExactly("candle is missing");
    }

    @Test
    void rejectsACandleForADayThatIsNotOverYet() {
        assertRejected(candle(TODAY.plusDays(1), "100", "105", "98", "103", 1),
                "date is in the future or its trading day is not over");
    }

    @Test
    void keepsTheFirstCandleOfADayAndRejectsRepeats() {
        Candle first = candle(DAY, "100", "105", "98", "103", 1);
        Candle repeat = candle(DAY, "101", "106", "99", "104", 2);

        CandleValidator.Result result = validator.validate(List.of(first, repeat), TODAY);

        assertThat(result.valid()).containsExactly(first);
        assertThat(result.rejected()).extracting(CandleValidator.Rejection::reason)
                .containsExactly("more than one candle for the same day");
    }

    @Test
    void oneBadCandleDoesNotAffectTheOthers() {
        Candle good = candle(DAY, "100", "105", "98", "103", 1);
        Candle bad = candle(DAY.minusDays(1), "100", "90", "98", "103", 1);

        CandleValidator.Result result = validator.validate(List.of(bad, good), TODAY);

        assertThat(result.valid()).containsExactly(good);
        assertThat(result.rejected()).hasSize(1);
    }

    private void assertRejected(Candle candle, String reason) {
        CandleValidator.Result result = validator.validate(List.of(candle), TODAY);

        assertThat(result.valid()).isEmpty();
        assertThat(result.rejected()).extracting(CandleValidator.Rejection::reason).containsExactly(reason);
    }

    private static Candle candle(LocalDate date, String open, String high, String low, String close, long volume) {
        return new Candle(date, new BigDecimal(open), new BigDecimal(high), new BigDecimal(low), new BigDecimal(close),
                volume);
    }
}
