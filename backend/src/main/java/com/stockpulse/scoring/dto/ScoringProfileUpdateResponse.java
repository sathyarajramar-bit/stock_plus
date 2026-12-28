package com.stockpulse.scoring.dto;

/** The profile as stored, and what recalculating all scores with it changed. */
public record ScoringProfileUpdateResponse(ScoringProfileResponse profile, ScoreRunResponse recalculation) {
}
