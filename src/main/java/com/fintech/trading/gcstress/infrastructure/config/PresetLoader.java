package com.fintech.trading.gcstress.infrastructure.config;

import com.fintech.trading.gcstress.domain.model.TestPreset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.*;

/**
 * Loads test presets from YAML configuration.
 *
 * <p>Presets are loaded from classpath:presets.yml on application startup
 * and cached for quick access during test configuration.</p>
 */
@Component
public class PresetLoader implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger log = LoggerFactory.getLogger(PresetLoader.class);

    private final ResourceLoader resourceLoader;
    private final Map<String, TestPreset> presets = new LinkedHashMap<>();

    public PresetLoader(ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        loadPresets();
    }

    private void loadPresets() {
        try {
            Resource resource = resourceLoader.getResource("classpath:presets.yml");
            if (!resource.exists()) {
                log.warn("Presets file not found: presets.yml");
                return;
            }

            Yaml yaml = new Yaml();
            try (InputStream is = resource.getInputStream()) {
                Map<String, Object> data = yaml.load(is);

                @SuppressWarnings("unchecked")
                List<Map<String, Object>> presetList = (List<Map<String, Object>>) data.get("presets");

                if (presetList != null) {
                    for (Map<String, Object> presetData : presetList) {
                        TestPreset preset = parsePreset(presetData);
                        presets.put(preset.id(), preset);
                    }
                }

                log.info("Loaded {} test presets", presets.size());
            }
        } catch (Exception e) {
            log.error("Failed to load presets: {}", e.getMessage());
        }
    }

    private TestPreset parsePreset(Map<String, Object> data) {
        return new TestPreset(
            getString(data, "id"),
            getString(data, "displayName"),
            getString(data, "description"),
            getString(data, "category", "demo"),
            getString(data, "allocationMode", "STEADY_LOAD"),
            getInt(data, "durationSeconds", 60),
            getInt(data, "warmupSeconds", 5),
            getInt(data, "concurrentThreads", 4),
            getString(data, "expectedImpact", "Medium")
        );
    }

    private String getString(Map<String, Object> data, String key) {
        return getString(data, key, "");
    }

    private String getString(Map<String, Object> data, String key, String defaultValue) {
        Object value = data.get(key);
        return value != null ? value.toString() : defaultValue;
    }

    private int getInt(Map<String, Object> data, String key, int defaultValue) {
        Object value = data.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        return defaultValue;
    }

    /**
     * Get a preset by ID.
     */
    public Optional<TestPreset> getPreset(String id) {
        return Optional.ofNullable(presets.get(id));
    }

    /**
     * Get all loaded presets.
     */
    public Collection<TestPreset> getAllPresets() {
        return Collections.unmodifiableCollection(presets.values());
    }

    /**
     * Get presets by category.
     */
    public List<TestPreset> getPresetsByCategory(String category) {
        return presets.values().stream()
            .filter(p -> p.category().equalsIgnoreCase(category))
            .toList();
    }
}
