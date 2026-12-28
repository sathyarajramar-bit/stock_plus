package com.stockpulse.screener.service;

import com.stockpulse.indicator.entity.TechnicalIndicator;
import com.stockpulse.screener.core.ScreenField;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Maps a stored indicator row to the fields screens and scores read. */
public final class IndicatorFields {

    private IndicatorFields() {
    }

    /** The values of a row by field; a value the history is too short for is left out. */
    public static Map<ScreenField, BigDecimal> of(TechnicalIndicator row) {
        // A HashMap, because it accepts the null values that are removed below.
        Map<ScreenField, BigDecimal> values = new HashMap<>();
        values.put(ScreenField.SMA_20, row.getSma20());
        values.put(ScreenField.SMA_50, row.getSma50());
        values.put(ScreenField.SMA_200, row.getSma200());
        values.put(ScreenField.EMA_20, row.getEma20());
        values.put(ScreenField.EMA_50, row.getEma50());
        values.put(ScreenField.RSI_14, row.getRsi14());
        values.put(ScreenField.MACD, row.getMacd());
        values.put(ScreenField.MACD_SIGNAL, row.getMacdSignal());
        values.put(ScreenField.MACD_HISTOGRAM, row.getMacdHistogram());
        values.put(ScreenField.BOLLINGER_UPPER, row.getBollingerUpper());
        values.put(ScreenField.BOLLINGER_MIDDLE, row.getBollingerMiddle());
        values.put(ScreenField.BOLLINGER_LOWER, row.getBollingerLower());
        values.put(ScreenField.ATR_14, row.getAtr14());
        values.put(ScreenField.STOCHASTIC_K, row.getStochasticK());
        values.put(ScreenField.STOCHASTIC_D, row.getStochasticD());
        values.put(ScreenField.AVG_VOLUME_20, row.getAverageVolume20());
        values.values().removeIf(Objects::isNull);
        return values;
    }
}
