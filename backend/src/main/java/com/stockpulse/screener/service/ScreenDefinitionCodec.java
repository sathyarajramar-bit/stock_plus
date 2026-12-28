package com.stockpulse.screener.service;

import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.screener.core.Comparison;
import com.stockpulse.screener.core.ConditionGroup;
import com.stockpulse.screener.core.InvalidScreenException;
import com.stockpulse.screener.core.Operand;
import com.stockpulse.screener.core.PatternSeen;
import com.stockpulse.screener.core.ScreenNode;
import com.stockpulse.screener.core.ScreenRules;
import com.stockpulse.screener.dto.ScreenNodeDto;
import com.stockpulse.screener.dto.ScreenNodeType;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Translates a screen between its three forms: the DTO of the API, the
 * validated rule tree the evaluator works on, and the JSON text that is stored.
 */
@Component
public class ScreenDefinitionCodec {

    private final JsonMapper jsonMapper;

    public ScreenDefinitionCodec(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    /**
     * The rule tree of a screen sent by a client.
     *
     * @throws BusinessException VALIDATION_FAILED, with a message for the user, when the screen is
     *                           incomplete or breaks a rule of {@link ScreenRules}
     */
    public ConditionGroup toScreen(ScreenNodeDto definition) {
        try {
            if (definition.type() != ScreenNodeType.GROUP) {
                throw new InvalidScreenException("The outermost part of a screen must be a group.");
            }
            ConditionGroup root = toGroup(definition);
            ScreenRules.validate(root);
            return root;
        } catch (InvalidScreenException ex) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, ex.getMessage());
        }
    }

    /** The DTO of a rule tree, holding only the properties that apply to each part. */
    public ScreenNodeDto toDto(ConditionGroup group) {
        return ScreenNodeDto.group(group.match(), group.children().stream().map(this::toDto).toList());
    }

    public String toJson(ConditionGroup screen) {
        return jsonMapper.writeValueAsString(toDto(screen));
    }

    /** Reads a stored screen. Stored screens were validated when they were saved. */
    public ConditionGroup fromJson(String json) {
        return toScreen(jsonMapper.readValue(json, ScreenNodeDto.class));
    }

    private ScreenNodeDto toDto(ScreenNode node) {
        return switch (node) {
            case ConditionGroup group -> toDto(group);
            case Comparison comparison -> comparison.operand().isField()
                    ? ScreenNodeDto.compare(comparison.field(), comparison.operator(), comparison.operand().field(),
                    comparison.operand().multiplier())
                    : ScreenNodeDto.compare(comparison.field(), comparison.operator(), comparison.operand().value());
            case PatternSeen pattern ->
                    ScreenNodeDto.pattern(pattern.pattern(), pattern.direction(), pattern.withinDays());
        };
    }

    private ScreenNode toNode(ScreenNodeDto dto) {
        return switch (dto.type()) {
            case GROUP -> toGroup(dto);
            case COMPARE -> new Comparison(dto.field(), dto.operator(),
                    new Operand(dto.value(), dto.compareTo(), dto.multiplier()));
            case PATTERN -> {
                if (dto.withinDays() == null) {
                    throw new InvalidScreenException("A pattern condition needs the number of trading days to "
                            + "look back.");
                }
                yield new PatternSeen(dto.pattern(), dto.direction(), dto.withinDays());
            }
        };
    }

    private ConditionGroup toGroup(ScreenNodeDto dto) {
        List<ScreenNodeDto> children = dto.children() == null ? List.of() : dto.children();
        return new ConditionGroup(dto.match(), children.stream().map(this::toNode).toList());
    }
}
