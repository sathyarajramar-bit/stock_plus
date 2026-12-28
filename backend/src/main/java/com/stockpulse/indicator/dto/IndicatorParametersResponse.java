package com.stockpulse.indicator.dto;

import com.stockpulse.indicator.core.StandardIndicators;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "The settings the stored indicators were calculated with")
public record IndicatorParametersResponse(
        int smaShort,
        int smaMedium,
        int smaLong,
        int emaShort,
        int emaMedium,
        int rsiPeriod,
        int macdFast,
        int macdSlow,
        int macdSignal,
        int bollingerPeriod,
        BigDecimal bollingerMultiplier,
        int atrPeriod,
        int stochasticLookback,
        int stochasticSmoothing,
        int stochasticSignal,
        int volumePeriod) {

    public static IndicatorParametersResponse standard() {
        return new IndicatorParametersResponse(StandardIndicators.SMA_SHORT, StandardIndicators.SMA_MEDIUM,
                StandardIndicators.SMA_LONG, StandardIndicators.EMA_SHORT, StandardIndicators.EMA_MEDIUM,
                StandardIndicators.RSI_PERIOD, StandardIndicators.MACD_FAST, StandardIndicators.MACD_SLOW,
                StandardIndicators.MACD_SIGNAL, StandardIndicators.BOLLINGER_PERIOD,
                StandardIndicators.BOLLINGER_MULTIPLIER, StandardIndicators.ATR_PERIOD,
                StandardIndicators.STOCHASTIC_LOOKBACK, StandardIndicators.STOCHASTIC_SMOOTHING,
                StandardIndicators.STOCHASTIC_SIGNAL, StandardIndicators.VOLUME_PERIOD);
    }
}
