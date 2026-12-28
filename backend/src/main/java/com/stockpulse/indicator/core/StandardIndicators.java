package com.stockpulse.indicator.core;

import com.stockpulse.common.market.Candle;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * The fixed set of indicators that is calculated and stored for every stock
 * and day, with the parameters most widely used for daily charts. Screening
 * and scoring read these stored values.
 */
public final class StandardIndicators {

    public static final int SMA_SHORT = 20;
    public static final int SMA_MEDIUM = 50;
    public static final int SMA_LONG = 200;
    public static final int EMA_SHORT = 20;
    public static final int EMA_MEDIUM = 50;
    public static final int RSI_PERIOD = 14;
    public static final int MACD_FAST = 12;
    public static final int MACD_SLOW = 26;
    public static final int MACD_SIGNAL = 9;
    public static final int BOLLINGER_PERIOD = 20;
    public static final BigDecimal BOLLINGER_MULTIPLIER = BigDecimal.valueOf(2);
    public static final int ATR_PERIOD = 14;
    public static final int STOCHASTIC_LOOKBACK = 14;
    public static final int STOCHASTIC_SMOOTHING = 3;
    public static final int STOCHASTIC_SIGNAL = 3;
    public static final int VOLUME_PERIOD = 20;

    private StandardIndicators() {
    }

    /**
     * @param candles the whole stored history of one stock, oldest first, one candle per day.
     *                The whole history, because averages that build on their previous
     *                value give the same result only when they start from the same day.
     * @return one snapshot per candle, in the same order
     * @throws IllegalArgumentException when the candles are not in strictly ascending date order
     */
    public static List<IndicatorSnapshot> calculate(List<Candle> candles) {
        requireAscendingDates(candles);
        List<BigDecimal> closes = candles.stream().map(Candle::close).toList();
        List<BigDecimal> volumes = candles.stream().map(candle -> BigDecimal.valueOf(candle.volume())).toList();

        List<BigDecimal> sma20 = Sma.calculate(closes, SMA_SHORT);
        List<BigDecimal> sma50 = Sma.calculate(closes, SMA_MEDIUM);
        List<BigDecimal> sma200 = Sma.calculate(closes, SMA_LONG);
        List<BigDecimal> ema20 = Ema.calculate(closes, EMA_SHORT);
        List<BigDecimal> ema50 = Ema.calculate(closes, EMA_MEDIUM);
        List<BigDecimal> rsi = Rsi.calculate(closes, RSI_PERIOD);
        Macd.Result macd = Macd.calculate(closes, MACD_FAST, MACD_SLOW, MACD_SIGNAL);
        BollingerBands.Result bands = BollingerBands.calculate(closes, BOLLINGER_PERIOD, BOLLINGER_MULTIPLIER);
        List<BigDecimal> atr = Atr.calculate(candles, ATR_PERIOD);
        Stochastic.Result stochastic =
                Stochastic.calculate(candles, STOCHASTIC_LOOKBACK, STOCHASTIC_SMOOTHING, STOCHASTIC_SIGNAL);
        List<BigDecimal> averageVolume = Sma.calculate(volumes, VOLUME_PERIOD);

        List<IndicatorSnapshot> snapshots = new ArrayList<>(candles.size());
        for (int i = 0; i < candles.size(); i++) {
            snapshots.add(new IndicatorSnapshot(candles.get(i).date(), sma20.get(i), sma50.get(i), sma200.get(i),
                    ema20.get(i), ema50.get(i), rsi.get(i), macd.macd().get(i), macd.signal().get(i),
                    macd.histogram().get(i), bands.upper().get(i), bands.middle().get(i), bands.lower().get(i),
                    atr.get(i), stochastic.k().get(i), stochastic.d().get(i), averageVolume.get(i)));
        }
        return snapshots;
    }

    private static void requireAscendingDates(List<Candle> candles) {
        for (int i = 1; i < candles.size(); i++) {
            if (!candles.get(i).date().isAfter(candles.get(i - 1).date())) {
                throw new IllegalArgumentException("Candles must be in ascending date order without repeats: "
                        + candles.get(i - 1).date() + " is followed by " + candles.get(i).date());
            }
        }
    }
}
