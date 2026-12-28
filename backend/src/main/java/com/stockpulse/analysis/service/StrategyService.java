package com.stockpulse.analysis.service;

import com.stockpulse.analysis.dto.StrategyRequest;
import com.stockpulse.analysis.dto.StrategyResponse;
import com.stockpulse.analysis.entity.TradingStrategy;
import com.stockpulse.analysis.repository.TradingStrategyRepository;
import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.exception.ResourceNotFoundException;
import com.stockpulse.screener.core.ConditionGroup;
import com.stockpulse.screener.core.ScreenRules;
import com.stockpulse.screener.service.ScreenDefinitionCodec;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and maintains the strategies the daily analysis works through. */
@Service
public class StrategyService {

    static final int MAX_STRATEGIES = 20;

    private final TradingStrategyRepository repository;
    private final ScreenDefinitionCodec codec;

    public StrategyService(TradingStrategyRepository repository, ScreenDefinitionCodec codec) {
        this.repository = repository;
        this.codec = codec;
    }

    @Transactional(readOnly = true)
    public List<StrategyResponse> listActive() {
        return repository.findByActiveTrueOrderByIdAsc().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<StrategyResponse> listAll() {
        return repository.findAllByOrderByIdAsc().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public TradingStrategy get(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Strategy", id));
    }

    @Transactional
    public StrategyResponse create(StrategyRequest request) {
        if (repository.count() >= MAX_STRATEGIES) {
            throw new BusinessException(ErrorCode.CONFLICT,
                    "There can be at most " + MAX_STRATEGIES + " strategies. Delete one first.");
        }
        Content content = validate(request, null);
        TradingStrategy strategy = new TradingStrategy(content.name(), content.description(), content.definition(),
                request.minScore(), request.maxStocks(), content.active());
        return toResponse(repository.saveAndFlush(strategy));
    }

    @Transactional
    public StrategyResponse update(Long id, StrategyRequest request) {
        TradingStrategy strategy = get(id);
        Content content = validate(request, id);
        strategy.update(content.name(), content.description(), content.definition(), request.minScore(),
                request.maxStocks(), content.active());
        return toResponse(repository.saveAndFlush(strategy));
    }

    /** Deletes a strategy and, with it, the analysis stored for it. */
    @Transactional
    public void delete(Long id) {
        TradingStrategy strategy = get(id);
        if (strategy.isSystemDefined()) {
            throw new BusinessException(ErrorCode.CONFLICT,
                    "A strategy delivered with the application cannot be deleted. Switch it off instead.");
        }
        repository.delete(strategy);
    }

    public StrategyResponse toResponse(TradingStrategy strategy) {
        ConditionGroup screen = screenOf(strategy);
        return new StrategyResponse(strategy.getId(), strategy.getName(), strategy.getDescription(),
                screen == null ? null : ScreenRules.describe(screen), screen == null ? null : codec.toDto(screen),
                strategy.getMinScore(), strategy.getMaxStocks(), strategy.isActive(), strategy.isSystemDefined(),
                strategy.getUpdatedAt());
    }

    /** The conditions of a strategy; null when it has none. */
    public ConditionGroup screenOf(TradingStrategy strategy) {
        return strategy.getDefinition() == null ? null : codec.fromJson(strategy.getDefinition());
    }

    private Content validate(StrategyRequest request, Long exceptId) {
        if (request.definition() == null && request.minScore() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "A strategy needs conditions, a lowest score, or both.");
        }
        String name = request.name().strip();
        if (repository.nameTaken(name, exceptId)) {
            throw new BusinessException(ErrorCode.CONFLICT, "There is already a strategy named '" + name + "'.");
        }
        // toScreen checks the conditions against the screening rules and refuses what breaks them.
        String definition = request.definition() == null ? null : codec.toJson(codec.toScreen(request.definition()));
        String description = request.description() == null || request.description().isBlank()
                ? null
                : request.description().strip();
        return new Content(name, description, definition, request.active() == null || request.active());
    }

    private record Content(String name, String description, String definition, boolean active) {
    }
}
