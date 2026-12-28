package com.stockpulse.screener.dto;

import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.core.PatternDirection;
import com.stockpulse.screener.core.ComparisonOperator;
import com.stockpulse.screener.core.FieldFamily;
import com.stockpulse.screener.core.GroupMatch;
import com.stockpulse.screener.core.ScreenField;
import com.stockpulse.screener.core.ScreenRules;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

/** Everything a client needs to build a screen: the vocabulary, the limits and some examples. */
public record ScreenCatalogueResponse(List<FieldInfo> fields, List<OperatorInfo> operators,
                                      List<PatternInfo> patterns, Limits limits, List<Example> examples) {

    /**
     * @param family two fields can be compared with each other only when their families are equal
     */
    public record FieldInfo(ScreenField field, String label, FieldFamily family, String description) {
    }

    /**
     * @param phrase the operator in words, for example "is above"
     * @param cross  true when the operator compares the screened day with the trading day before it
     */
    public record OperatorInfo(ComparisonOperator operator, String phrase, boolean cross) {
    }

    public record PatternInfo(CandlestickPattern pattern, String name, PatternDirection direction) {
    }

    public record Limits(int maxConditions, int maxGroupDepth, int maxPatternDays, BigDecimal maxMultiplier,
                         int maxSavedScreens) {
    }

    /** A ready-made screen to start from. */
    public record Example(String name, @Schema(description = "What the screen selects") String description,
                          ScreenNodeDto definition) {
    }

    public static ScreenCatalogueResponse standard(int maxSavedScreens) {
        return new ScreenCatalogueResponse(
                Stream.of(ScreenField.values())
                        .map(field -> new FieldInfo(field, field.label(), field.family(), field.description()))
                        .toList(),
                Stream.of(ComparisonOperator.values())
                        .map(operator -> new OperatorInfo(operator, operator.phrase(), operator.isCross()))
                        .toList(),
                Stream.of(CandlestickPattern.values())
                        .map(pattern -> new PatternInfo(pattern, pattern.displayName(), pattern.direction()))
                        .toList(),
                new Limits(ScreenRules.MAX_CONDITIONS, ScreenRules.MAX_GROUP_DEPTH, ScreenRules.MAX_PATTERN_DAYS,
                        ScreenRules.MAX_MULTIPLIER, maxSavedScreens),
                standardExamples());
    }

    private static List<Example> standardExamples() {
        ScreenNodeDto emaAbove = ScreenNodeDto.compare(ScreenField.EMA_20, ComparisonOperator.GREATER_THAN,
                ScreenField.EMA_50, null);
        return List.of(
                example("RSI below 30", "Stocks whose 14-day RSI is below 30. Such readings are traditionally "
                                + "called oversold; that describes past prices and forecasts nothing.",
                        ScreenNodeDto.compare(ScreenField.RSI_14, ComparisonOperator.LESS_THAN,
                                BigDecimal.valueOf(30))),
                example("RSI above 50", "Stocks whose 14-day RSI is above 50: gains outweighed losses over "
                                + "the last 14 days.",
                        ScreenNodeDto.compare(ScreenField.RSI_14, ComparisonOperator.GREATER_THAN,
                                BigDecimal.valueOf(50))),
                example("EMA 20 above EMA 50", "Stocks whose 20-day exponential average is above the 50-day "
                        + "one: recent closes are higher than the closes of the last 50 days on average.", emaAbove),
                example("MACD crossed above its signal line", "Stocks whose MACD line was at or below its "
                                + "signal line on the previous trading day and is above it on the screened day.",
                        ScreenNodeDto.compare(ScreenField.MACD, ComparisonOperator.CROSSES_ABOVE,
                                ScreenField.MACD_SIGNAL, null)),
                example("Volume above its 20-day average", "Stocks that traded more shares on the screened day "
                                + "than on an average day of the last 20.",
                        ScreenNodeDto.compare(ScreenField.VOLUME, ComparisonOperator.GREATER_THAN,
                                ScreenField.AVG_VOLUME_20, null)),
                example("Close crossed above the 20-day high", "Stocks that closed above the highest high of "
                                + "the 20 trading days before, having closed at or below that level the day "
                                + "before. The 20-day high is one common way to define a resistance level.",
                        ScreenNodeDto.compare(ScreenField.CLOSE, ComparisonOperator.CROSSES_ABOVE,
                                ScreenField.HIGHEST_HIGH_20, null)),
                new Example("Combined conditions", "Shows how conditions are combined: EMA 20 above EMA 50, "
                        + "and either RSI below 45 or a pattern with a bullish reading in the last 3 trading days.",
                        ScreenNodeDto.group(GroupMatch.ALL, List.of(emaAbove,
                                ScreenNodeDto.group(GroupMatch.ANY, List.of(
                                        ScreenNodeDto.compare(ScreenField.RSI_14, ComparisonOperator.LESS_THAN,
                                                BigDecimal.valueOf(45)),
                                        ScreenNodeDto.pattern(null, PatternDirection.BULLISH, 3)))))));
    }

    private static Example example(String name, String description, ScreenNodeDto condition) {
        return new Example(name, description, ScreenNodeDto.group(GroupMatch.ALL, List.of(condition)));
    }
}
