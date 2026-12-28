package com.stockpulse.marketdata.provider.mock;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Generates sample daily candles as a random walk.
 *
 * <p>The prices are invented. They are not, and are not derived from, the real
 * prices of any stock; only their shape (daily moves of a percent or two, gaps,
 * volume that rises on big moves) resembles a market, so that charts and
 * indicators have something realistic to work on.
 *
 * <p>The walk is reproducible: every weekday's move is computed from the symbol
 * and the date alone, and a price is the product of all moves since a fixed
 * start date. Asking for any range, in any order, any number of times therefore
 * yields the same candle for the same day, as real history would.
 */
final class MockPriceGenerator {

    /** The walk starts here; there is no sample history before it. */
    static final LocalDate START = LocalDate.of(2016, 1, 1);

    /** Prices move in steps of five paise, the tick size of most NSE shares. */
    private static final BigDecimal TICK = new BigDecimal("0.05");

    private static final double DAILY_DRIFT = 0.0003;
    private static final double DAILY_VOLATILITY = 0.016;
    private static final double MAX_DAILY_MOVE = 0.15;
    private static final double MIN_PRICE = 5.0;

    List<Candle> generate(String symbol, LocalDate from, LocalDate to) {
        List<Candle> candles = new ArrayList<>();
        double previousClose = startPrice(symbol);
        long averageVolume = averageVolume(symbol);

        for (LocalDate day = START; !day.isAfter(to); day = day.plusDays(1)) {
            if (isWeekend(day)) {
                continue;
            }
            SplittableRandom random = new SplittableRandom(seed(symbol, day));
            double move = clamp(DAILY_DRIFT + DAILY_VOLATILITY * random.nextGaussian());
            double gap = clamp(0.3 * DAILY_VOLATILITY * random.nextGaussian());

            double open = Math.max(MIN_PRICE, previousClose * (1 + gap));
            double close = Math.max(MIN_PRICE, previousClose * (1 + move));
            double high = Math.max(open, close) * (1 + 0.5 * DAILY_VOLATILITY * Math.abs(random.nextGaussian()));
            double low = Math.min(open, close) * (1 - 0.5 * DAILY_VOLATILITY * Math.abs(random.nextGaussian()));
            long volume = Math.round(averageVolume * Math.exp(0.4 * random.nextGaussian()) * (1 + 8 * Math.abs(move)));

            if (!day.isBefore(from)) {
                candles.add(candle(day, open, high, low, close, volume));
            }
            previousClose = close;
        }
        return candles;
    }

    private static Candle candle(LocalDate day, double open, double high, double low, double close, long volume) {
        BigDecimal roundedOpen = toTick(open);
        BigDecimal roundedClose = toTick(close);
        // Rounding must not push the high below, or the low above, the open and close.
        BigDecimal roundedHigh = toTick(high).max(roundedOpen).max(roundedClose);
        BigDecimal roundedLow = toTick(low).min(roundedOpen).min(roundedClose);
        return new Candle(day, roundedOpen, roundedHigh, roundedLow, roundedClose, volume);
    }

    private static BigDecimal toTick(double price) {
        return BigDecimal.valueOf(price).divide(TICK, 0, RoundingMode.HALF_UP).multiply(TICK);
    }

    /** Somewhere between 100 and 4000, fixed per symbol. */
    private static double startPrice(String symbol) {
        return 100 + Math.floorMod(symbol.hashCode() * 31L, 3900);
    }

    /** Somewhere between 0.5 and 10 million shares a day, fixed per symbol. */
    private static long averageVolume(String symbol) {
        return 500_000 + Math.floorMod(symbol.hashCode() * 131L, 9_500_000);
    }

    /** String.hashCode is specified by the language, so the seed is the same on every JVM. */
    private static long seed(String symbol, LocalDate day) {
        return symbol.hashCode() * 0x9E3779B97F4A7C15L + day.toEpochDay();
    }

    private static double clamp(double move) {
        return Math.max(-MAX_DAILY_MOVE, Math.min(MAX_DAILY_MOVE, move));
    }

    private static boolean isWeekend(LocalDate day) {
        return day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY;
    }
}
