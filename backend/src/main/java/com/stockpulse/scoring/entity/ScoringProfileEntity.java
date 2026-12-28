package com.stockpulse.scoring.entity;

import com.stockpulse.common.audit.AuditableEntity;
import com.stockpulse.scoring.core.ScoreComponent;
import com.stockpulse.scoring.core.ScoringProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.EnumMap;
import java.util.Map;

/** The stored form of a {@link ScoringProfile}. */
@Entity
@Table(name = "scoring_profiles")
public class ScoringProfileEntity extends AuditableEntity {

    /** Name of the profile every score is calculated with. */
    public static final String DEFAULT_NAME = "Default";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "weight_rsi", nullable = false)
    private int weightRsi;

    @Column(name = "weight_macd", nullable = false)
    private int weightMacd;

    @Column(name = "weight_ema_trend", nullable = false)
    private int weightEmaTrend;

    @Column(name = "weight_volume", nullable = false)
    private int weightVolume;

    @Column(name = "weight_pattern", nullable = false)
    private int weightPattern;

    @Column(name = "weight_breakout", nullable = false)
    private int weightBreakout;

    @Column(name = "weight_risk_reward", nullable = false)
    private int weightRiskReward;

    @Column(name = "strong_min", nullable = false)
    private int strongMin;

    @Column(name = "potential_min", nullable = false)
    private int potentialMin;

    @Column(name = "neutral_min", nullable = false)
    private int neutralMin;

    protected ScoringProfileEntity() {
        // for JPA
    }

    public ScoringProfile toProfile() {
        Map<ScoreComponent, Integer> weights = new EnumMap<>(ScoreComponent.class);
        weights.put(ScoreComponent.RSI, weightRsi);
        weights.put(ScoreComponent.MACD, weightMacd);
        weights.put(ScoreComponent.EMA_TREND, weightEmaTrend);
        weights.put(ScoreComponent.VOLUME, weightVolume);
        weights.put(ScoreComponent.PATTERN, weightPattern);
        weights.put(ScoreComponent.BREAKOUT, weightBreakout);
        weights.put(ScoreComponent.RISK_REWARD, weightRiskReward);
        return new ScoringProfile(weights, strongMin, potentialMin, neutralMin);
    }

    public void apply(ScoringProfile profile) {
        weightRsi = profile.weight(ScoreComponent.RSI);
        weightMacd = profile.weight(ScoreComponent.MACD);
        weightEmaTrend = profile.weight(ScoreComponent.EMA_TREND);
        weightVolume = profile.weight(ScoreComponent.VOLUME);
        weightPattern = profile.weight(ScoreComponent.PATTERN);
        weightBreakout = profile.weight(ScoreComponent.BREAKOUT);
        weightRiskReward = profile.weight(ScoreComponent.RISK_REWARD);
        strongMin = profile.strongMin();
        potentialMin = profile.potentialMin();
        neutralMin = profile.neutralMin();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
