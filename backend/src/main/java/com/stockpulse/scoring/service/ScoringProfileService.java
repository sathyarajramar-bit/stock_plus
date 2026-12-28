package com.stockpulse.scoring.service;

import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.scoring.core.Classification;
import com.stockpulse.scoring.core.ScoreCalculator;
import com.stockpulse.scoring.core.ScoreComponent;
import com.stockpulse.scoring.core.ScoringProfile;
import com.stockpulse.scoring.dto.ScoreRunResponse;
import com.stockpulse.scoring.dto.ScoringProfileRequest;
import com.stockpulse.scoring.dto.ScoringProfileResponse;
import com.stockpulse.scoring.dto.ScoringProfileResponse.ClassificationRange;
import com.stockpulse.scoring.dto.ScoringProfileResponse.ComponentWeight;
import com.stockpulse.scoring.dto.ScoringProfileUpdateResponse;
import com.stockpulse.scoring.entity.ScoringProfileEntity;
import com.stockpulse.scoring.repository.ScoringProfileRepository;
import java.util.List;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and changes the profile scores are calculated with. */
@Service
public class ScoringProfileService {

    private static final Logger log = LoggerFactory.getLogger(ScoringProfileService.class);

    private final ScoringProfileRepository profileRepository;
    private final ScoreCalculationService calculationService;

    public ScoringProfileService(ScoringProfileRepository profileRepository,
                                 ScoreCalculationService calculationService) {
        this.profileRepository = profileRepository;
        this.calculationService = calculationService;
    }

    @Transactional(readOnly = true)
    public ScoringProfileResponse getProfile() {
        return toResponse(current());
    }

    /**
     * Stores new weights and thresholds and recalculates every score with them, so that stored
     * scores never mix two profiles.
     *
     * @throws BusinessException VALIDATION_FAILED when the weights or thresholds break a rule
     */
    public ScoringProfileUpdateResponse update(ScoringProfileRequest request) {
        ScoringProfile profile;
        try {
            profile = new ScoringProfile(request.weights(), request.strongMin(), request.potentialMin(),
                    request.neutralMin());
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, ex.getMessage());
        }
        ScoringProfileEntity entity = current();
        entity.apply(profile);
        entity = profileRepository.saveAndFlush(entity);
        log.info("Scoring profile '{}' changed; recalculating all scores", entity.getName());
        ScoreRunResponse run = calculationService.recalculateAll(Exchange.NSE);
        return new ScoringProfileUpdateResponse(toResponse(entity), run);
    }

    /** The profile every score is calculated with. The migration creates it. */
    ScoringProfileEntity current() {
        return profileRepository.findByName(ScoringProfileEntity.DEFAULT_NAME)
                .orElseThrow(() -> new IllegalStateException("The default scoring profile is missing"));
    }

    private static ScoringProfileResponse toResponse(ScoringProfileEntity entity) {
        ScoringProfile profile = entity.toProfile();
        List<ComponentWeight> components = Stream.of(ScoreComponent.values())
                .map(component -> new ComponentWeight(component, component.label(), component.description(),
                        component.rule(), profile.weight(component)))
                .toList();
        List<ClassificationRange> ranges = List.of(
                range(Classification.STRONG_CANDIDATE, profile.strongMin()),
                range(Classification.POTENTIAL_CANDIDATE, profile.potentialMin()),
                range(Classification.NEUTRAL, profile.neutralMin()),
                range(Classification.WEAK_CANDIDATE, 0));
        return new ScoringProfileResponse(entity.getName(), components, ranges,
                ScoreCalculator.MIN_COVERAGE_PERCENT, entity.getUpdatedAt());
    }

    private static ClassificationRange range(Classification classification, int minScore) {
        return new ClassificationRange(classification, classification.label(), minScore);
    }
}
