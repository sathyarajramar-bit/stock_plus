package com.stockpulse.indicator.dto;

import com.stockpulse.indicator.entity.TechnicalIndicator;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Indicators of one trading day. A value is absent while the history is too short for it.")
public record IndicatorPointResponse(
        LocalDate date,
        BigDecimal sma20,
        BigDecimal sma50,
        BigDecimal sma200,
        BigDecimal ema20,
        BigDecimal ema50,
        BigDecimal rsi14,
        BigDecimal macd,
        BigDecimal macdSignal,
        BigDecimal macdHistogram,
        BigDecimal bollingerUpper,
        BigDecimal bollingerMiddle,
        BigDecimal bollingerLower,
        BigDecimal atr14,
        BigDecimal stochasticK,
        BigDecimal stochasticD,
        BigDecimal averageVolume20) {

    public static IndicatorPointResponse from(TechnicalIndicator row) {
        return new IndicatorPointResponse(row.getTradeDate(), row.getSma20(), row.getSma50(), row.getSma200(),
                row.getEma20(), row.getEma50(), row.getRsi14(), row.getMacd(), row.getMacdSignal(),
                row.getMacdHistogram(), row.getBollingerUpper(), row.getBollingerMiddle(), row.getBollingerLower(),
                row.getAtr14(), row.getStochasticK(), row.getStochasticD(), row.getAverageVolume20());
    }
}
