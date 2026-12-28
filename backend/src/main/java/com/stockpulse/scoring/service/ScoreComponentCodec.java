package com.stockpulse.scoring.service;

import com.stockpulse.scoring.core.ComponentScore;
import com.stockpulse.scoring.dto.ScoreComponentResponse;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Translates the component ratings of a score to and from the JSON text they are stored as. */
@Component
public class ScoreComponentCodec {

    private static final TypeReference<List<ScoreComponentResponse>> LIST = new TypeReference<>() {
    };

    private final JsonMapper jsonMapper;

    public ScoreComponentCodec(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public String toJson(List<ComponentScore> components) {
        return jsonMapper.writeValueAsString(components.stream()
                .map(component -> new ScoreComponentResponse(component.component(), component.component().label(),
                        component.points(), component.weight(), component.explanation()))
                .toList());
    }

    public List<ScoreComponentResponse> fromJson(String json) {
        return jsonMapper.readValue(json, LIST);
    }
}
