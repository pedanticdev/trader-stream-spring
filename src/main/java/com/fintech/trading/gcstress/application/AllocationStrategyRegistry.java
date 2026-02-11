package com.fintech.trading.gcstress.application;

import com.fintech.trading.gcstress.domain.model.AllocationMode;
import com.fintech.trading.gcstress.domain.port.AllocationStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Registry for allocation strategies.
 *
 * <p>Auto-discovers all {@link AllocationStrategy} beans and provides
 * lookup by mode name.</p>
 */
@Component
public class AllocationStrategyRegistry {

    private static final Logger log = LoggerFactory.getLogger(AllocationStrategyRegistry.class);

    private final Map<String, AllocationStrategy> strategiesByName;
    private final List<AllocationStrategy> allStrategies;

    public AllocationStrategyRegistry(List<AllocationStrategy> strategies) {
        this.allStrategies = List.copyOf(strategies);
        this.strategiesByName = strategies.stream()
            .collect(Collectors.toMap(
                s -> s.mode().name().toLowerCase(),
                Function.identity(),
                (existing, replacement) -> {
                    log.warn("Duplicate strategy for mode: {}, keeping first", existing.mode().name());
                    return existing;
                }
            ));

        log.info("Registered {} allocation strategies: {}",
            strategies.size(),
            strategies.stream().map(s -> s.mode().name()).toList());
    }

    /**
     * Get a strategy by mode name (case-insensitive).
     *
     * @param modeName The mode name (e.g., "STEADY_LOAD", "HUMONGOUS")
     * @return The strategy or empty if not found
     */
    public Optional<AllocationStrategy> getStrategy(String modeName) {
        if (modeName == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(strategiesByName.get(modeName.toLowerCase()));
    }

    /**
     * Get a strategy by allocation mode.
     *
     * @param mode The allocation mode
     * @return The strategy or empty if not found
     */
    public Optional<AllocationStrategy> getStrategy(AllocationMode mode) {
        return getStrategy(mode.name());
    }

    /**
     * Get all registered strategies.
     *
     * @return Collection of all strategies
     */
    public Collection<AllocationStrategy> getAllStrategies() {
        return allStrategies;
    }

    /**
     * Get all available mode names.
     *
     * @return List of mode names
     */
    public List<String> getAvailableModes() {
        return allStrategies.stream()
            .map(s -> s.mode().name())
            .toList();
    }

    /**
     * Check if a mode is available.
     *
     * @param modeName The mode name to check
     * @return true if the mode is registered
     */
    public boolean hasMode(String modeName) {
        return modeName != null && strategiesByName.containsKey(modeName.toLowerCase());
    }

    /**
     * Get the default strategy (CROSS_GEN_REFS).
     *
     * @return The default strategy
     */
    public AllocationStrategy getDefaultStrategy() {
        return getStrategy("CROSS_GEN_REFS")
            .or(() -> allStrategies.stream().findFirst())
            .orElseThrow(() -> new IllegalStateException("No allocation strategies registered"));
    }
}
