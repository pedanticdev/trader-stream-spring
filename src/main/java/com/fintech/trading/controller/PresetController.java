package com.fintech.trading.controller;

import com.fintech.trading.gcstress.domain.model.TestConfiguration;
import com.fintech.trading.gcstress.domain.model.TestPreset;
import com.fintech.trading.gcstress.domain.port.TestOrchestrator;
import com.fintech.trading.gcstress.infrastructure.config.PresetLoader;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collection;
import java.util.List;

/**
 * REST API for managing and executing test presets.
 */
@RestController
@RequestMapping("/api/v1/presets")
public class PresetController {

    private final PresetLoader presetLoader;
    private final TestOrchestrator testOrchestrator;

    public PresetController(PresetLoader presetLoader, TestOrchestrator testOrchestrator) {
        this.presetLoader = presetLoader;
        this.testOrchestrator = testOrchestrator;
    }

    /**
     * List all available presets.
     */
    @GetMapping
    public Collection<TestPreset> getAllPresets() {
        return presetLoader.getAllPresets();
    }

    /**
     * Get presets filtered by category.
     */
    @GetMapping("/category/{category}")
    public List<TestPreset> getPresetsByCategory(@PathVariable String category) {
        return presetLoader.getPresetsByCategory(category);
    }

    /**
     * Get a specific preset by ID.
     */
    @GetMapping("/{id}")
    public ResponseEntity<TestPreset> getPreset(@PathVariable String id) {
        return presetLoader.getPreset(id)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Run a preset test.
     */
    @PostMapping("/{id}/run")
    public ResponseEntity<TestConfiguration> runPreset(@PathVariable String id) {
        return presetLoader.getPreset(id)
            .map(preset -> {
                TestConfiguration config = preset.toConfiguration();
                testOrchestrator.runTest(config);
                return ResponseEntity.ok(config);
            })
            .orElse(ResponseEntity.notFound().build());
    }
}
