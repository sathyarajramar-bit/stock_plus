package com.stockpulse.screener.core;

/**
 * Everything a screening condition can look at for a stock on one trading day.
 * The codes are part of the API and of stored screens: never rename one.
 */
public enum ScreenField {

    CLOSE("Close", FieldFamily.PRICE, 2, "Closing price of the day."),
    OPEN("Open", FieldFamily.PRICE, 2, "Opening price of the day."),
    HIGH("High", FieldFamily.PRICE, 2, "Highest price of the day."),
    LOW("Low", FieldFamily.PRICE, 2, "Lowest price of the day."),
    CHANGE_PERCENT("Change %", FieldFamily.PERCENT, 2, "Close compared with the previous close, in percent."),
    VOLUME("Volume", FieldFamily.VOLUME, 0, "Shares traded on the day."),
    AVG_VOLUME_20("Average volume (20)", FieldFamily.VOLUME, 0,
            "Average daily volume of the last 20 trading days, the day included."),
    SMA_20("SMA (20)", FieldFamily.PRICE, 2, "Simple moving average of the last 20 closes."),
    SMA_50("SMA (50)", FieldFamily.PRICE, 2, "Simple moving average of the last 50 closes."),
    SMA_200("SMA (200)", FieldFamily.PRICE, 2, "Simple moving average of the last 200 closes."),
    EMA_20("EMA (20)", FieldFamily.PRICE, 2, "Exponential moving average of the close over 20 days."),
    EMA_50("EMA (50)", FieldFamily.PRICE, 2, "Exponential moving average of the close over 50 days."),
    BOLLINGER_UPPER("Bollinger upper band", FieldFamily.PRICE, 2,
            "SMA (20) plus two standard deviations of the last 20 closes."),
    BOLLINGER_MIDDLE("Bollinger middle band", FieldFamily.PRICE, 2, "The SMA (20) the bands are drawn around."),
    BOLLINGER_LOWER("Bollinger lower band", FieldFamily.PRICE, 2,
            "SMA (20) minus two standard deviations of the last 20 closes."),
    HIGHEST_HIGH_20("20-day high", FieldFamily.PRICE, 2, 20,
            "Highest high of the 20 trading days before the day. Often read as a resistance level."),
    HIGHEST_HIGH_50("50-day high", FieldFamily.PRICE, 2, 50,
            "Highest high of the 50 trading days before the day."),
    HIGHEST_HIGH_250("250-day high", FieldFamily.PRICE, 2, 250,
            "Highest high of the 250 trading days before the day, about one year."),
    LOWEST_LOW_20("20-day low", FieldFamily.PRICE, 2, 20,
            "Lowest low of the 20 trading days before the day. Often read as a support level."),
    LOWEST_LOW_50("50-day low", FieldFamily.PRICE, 2, 50, "Lowest low of the 50 trading days before the day."),
    LOWEST_LOW_250("250-day low", FieldFamily.PRICE, 2, 250,
            "Lowest low of the 250 trading days before the day, about one year."),
    RSI_14("RSI (14)", FieldFamily.OSCILLATOR, 2, "Relative strength index over 14 days, between 0 and 100."),
    STOCHASTIC_K("Stochastic %K", FieldFamily.OSCILLATOR, 2,
            "Where the close lies in the range of the last 14 days, between 0 and 100, smoothed over 3 days."),
    STOCHASTIC_D("Stochastic %D", FieldFamily.OSCILLATOR, 2, "Average of %K over 3 days."),
    MACD("MACD line", FieldFamily.MACD, 2, "EMA (12) minus EMA (26) of the close."),
    MACD_SIGNAL("MACD signal line", FieldFamily.MACD, 2, "EMA (9) of the MACD line."),
    MACD_HISTOGRAM("MACD histogram", FieldFamily.MACD, 2, "MACD line minus signal line."),
    ATR_14("ATR (14)", FieldFamily.RANGE, 2, "Average true range over 14 days, in rupees.");

    private final String label;
    private final FieldFamily family;
    private final int decimals;
    private final int priorDays;
    private final String description;

    ScreenField(String label, FieldFamily family, int decimals, String description) {
        this(label, family, decimals, 0, description);
    }

    ScreenField(String label, FieldFamily family, int decimals, int priorDays, String description) {
        this.label = label;
        this.family = family;
        this.decimals = decimals;
        this.priorDays = priorDays;
        this.description = description;
    }

    public String label() {
        return label;
    }

    public FieldFamily family() {
        return family;
    }

    /** Decimals shown when a value of this field is quoted in an explanation. */
    public int decimals() {
        return decimals;
    }

    /**
     * For a high or low over a window: the number of trading days before the
     * day that the window covers. Zero for every other field.
     */
    public int priorDays() {
        return priorDays;
    }

    public String description() {
        return description;
    }
}
