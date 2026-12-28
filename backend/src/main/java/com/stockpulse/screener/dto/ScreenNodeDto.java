package com.stockpulse.screener.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.core.PatternDirection;
import com.stockpulse.screener.core.ComparisonOperator;
import com.stockpulse.screener.core.GroupMatch;
import com.stockpulse.screener.core.ScreenField;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * One part of a screen, in the form it travels over the API and is stored in.
 * {@code type} says which of the other properties apply; the rest are left out.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "A part of a screen. GROUP uses match and children. COMPARE uses field, operator and "
        + "either value or compareTo (with an optional multiplier). PATTERN uses withinDays and either pattern "
        + "or direction.")
public record ScreenNodeDto(
        @NotNull ScreenNodeType type,
        @Schema(description = "GROUP: ALL when every member must be met, ANY when one is enough") GroupMatch match,
        @Schema(description = "GROUP: its members") @Valid @Size(max = 20) List<@NotNull ScreenNodeDto> children,
        @Schema(description = "COMPARE: the left side") ScreenField field,
        @Schema(description = "COMPARE: how the left side relates to the right side") ComparisonOperator operator,
        @Schema(description = "COMPARE: a fixed number as the right side") BigDecimal value,
        @Schema(description = "COMPARE: another field as the right side") ScreenField compareTo,
        @Schema(description = "COMPARE: factor applied to compareTo; 1 when left out") BigDecimal multiplier,
        @Schema(description = "PATTERN: the pattern to look for") CandlestickPattern pattern,
        @Schema(description = "PATTERN: any pattern with this traditional reading") PatternDirection direction,
        @Schema(description = "PATTERN: trading days to look back; 1 is the screened day alone")
        Integer withinDays) {

    public static ScreenNodeDto group(GroupMatch match, List<ScreenNodeDto> children) {
        return new ScreenNodeDto(ScreenNodeType.GROUP, match, children, null, null, null, null, null, null, null,
                null);
    }

    public static ScreenNodeDto compare(ScreenField field, ComparisonOperator operator, BigDecimal value) {
        return new ScreenNodeDto(ScreenNodeType.COMPARE, null, null, field, operator, value, null, null, null, null,
                null);
    }

    public static ScreenNodeDto compare(ScreenField field, ComparisonOperator operator, ScreenField compareTo,
                                        BigDecimal multiplier) {
        return new ScreenNodeDto(ScreenNodeType.COMPARE, null, null, field, operator, null, compareTo, multiplier,
                null, null, null);
    }

    public static ScreenNodeDto pattern(CandlestickPattern pattern, PatternDirection direction, int withinDays) {
        return new ScreenNodeDto(ScreenNodeType.PATTERN, null, null, null, null, null, null, null, pattern,
                direction, withinDays);
    }
}
