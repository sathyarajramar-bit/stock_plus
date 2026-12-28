package com.stockpulse.screener.service;

import com.stockpulse.common.exception.BusinessException;
import com.stockpulse.common.exception.ErrorCode;
import com.stockpulse.common.exception.ResourceNotFoundException;
import com.stockpulse.screener.core.ConditionGroup;
import com.stockpulse.screener.core.ScreenRules;
import com.stockpulse.screener.dto.SaveScreenRequest;
import com.stockpulse.screener.dto.ScreenCatalogueResponse;
import com.stockpulse.screener.dto.ScreenResponse;
import com.stockpulse.screener.entity.Screen;
import com.stockpulse.screener.repository.ScreenRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The screens a user saved. A user sees and changes only their own. */
@Service
@Transactional
public class ScreenService {

    /** Enough for any one person's use; a bound on what one account can store. */
    static final int MAX_SCREENS_PER_USER = 50;

    private static final Logger log = LoggerFactory.getLogger(ScreenService.class);

    private final ScreenRepository screenRepository;
    private final ScreenDefinitionCodec codec;

    public ScreenService(ScreenRepository screenRepository, ScreenDefinitionCodec codec) {
        this.screenRepository = screenRepository;
        this.codec = codec;
    }

    @Transactional(readOnly = true)
    public ScreenCatalogueResponse getCatalogue() {
        return ScreenCatalogueResponse.standard(MAX_SCREENS_PER_USER);
    }

    @Transactional(readOnly = true)
    public List<ScreenResponse> list(Long userId) {
        return screenRepository.findOfUser(userId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ScreenResponse get(Long userId, Long screenId) {
        return toResponse(find(userId, screenId));
    }

    public ScreenResponse create(Long userId, SaveScreenRequest request) {
        ConditionGroup definition = codec.toScreen(request.definition());
        String name = request.name().strip();
        if (screenRepository.countByUserId(userId) >= MAX_SCREENS_PER_USER) {
            throw new BusinessException(ErrorCode.CONFLICT, "You can save at most " + MAX_SCREENS_PER_USER
                    + " screens. Delete one you no longer need.");
        }
        requireFreeName(userId, name, null);
        Screen screen = save(new Screen(userId, name, clean(request.description()), codec.toJson(definition)));
        log.info("User {} saved screen {}", userId, screen.getId());
        return toResponse(screen);
    }

    public ScreenResponse update(Long userId, Long screenId, SaveScreenRequest request) {
        ConditionGroup definition = codec.toScreen(request.definition());
        String name = request.name().strip();
        Screen screen = find(userId, screenId);
        requireFreeName(userId, name, screenId);
        screen.update(name, clean(request.description()), codec.toJson(definition));
        return toResponse(save(screen));
    }

    public void delete(Long userId, Long screenId) {
        screenRepository.delete(find(userId, screenId));
        log.info("User {} deleted screen {}", userId, screenId);
    }

    /** Another user's screen is reported as not found, so that its existence is not revealed. */
    private Screen find(Long userId, Long screenId) {
        return screenRepository.findByIdAndUserId(screenId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Screen", screenId));
    }

    private void requireFreeName(Long userId, String name, Long exceptId) {
        if (screenRepository.nameTaken(userId, name, exceptId)) {
            throw nameTaken(name);
        }
    }

    /** The unique index is the final word on names: two requests at once cannot both pass the check above. */
    private Screen save(Screen screen) {
        try {
            return screenRepository.saveAndFlush(screen);
        } catch (DataIntegrityViolationException ex) {
            throw nameTaken(screen.getName());
        }
    }

    private static BusinessException nameTaken(String name) {
        return new BusinessException(ErrorCode.CONFLICT, "You already have a screen named \"" + name + "\".");
    }

    private static String clean(String description) {
        return description == null || description.isBlank() ? null : description.strip();
    }

    private ScreenResponse toResponse(Screen screen) {
        ConditionGroup definition = codec.fromJson(screen.getDefinition());
        return new ScreenResponse(screen.getId(), screen.getName(), screen.getDescription(),
                ScreenRules.describe(definition), codec.toDto(definition), screen.getCreatedAt(),
                screen.getUpdatedAt());
    }
}
