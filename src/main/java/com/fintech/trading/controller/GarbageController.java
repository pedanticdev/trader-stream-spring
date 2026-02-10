package com.fintech.trading.controller;

import com.fintech.trading.service.MemoryPressureService;
import org.springframework.web.bind.annotation.*;

/**
 * Controller for manually triggering memory pressure generation
 * to stress test GC behavior.
 */
@RestController
@RequestMapping("/api/v1/gc")
public class GarbageController {

    private final MemoryPressureService memoryPressureService;

    public GarbageController(MemoryPressureService memoryPressureService) {
        this.memoryPressureService = memoryPressureService;
    }

    /**
     * Generate memory pressure to stress the GC.
     *
     * @param mode Allocation mode (STEADY_LOAD, PROMOTION_STORM, FRAGMENTATION, CROSS_GEN_REFS)
     */
    @PostMapping("/start-pressure")
    public String startPressure(@RequestParam(defaultValue = "STEADY_LOAD") String mode) {
        try {
            MemoryPressureService.AllocationMode allocationMode =
                    MemoryPressureService.AllocationMode.valueOf(mode.toUpperCase());
            memoryPressureService.startPressure(allocationMode);
            return String.format("Started %s memory pressure", mode);
        } catch (IllegalArgumentException e) {
            return "Invalid mode. Use: STEADY_LOAD, PROMOTION_STORM, FRAGMENTATION, or CROSS_GEN_REFS";
        }
    }

    /**
     * Stop memory pressure generation.
     */
    @PostMapping("/stop-pressure")
    public String stopPressure() {
        memoryPressureService.stopPressure();
        return "Memory pressure stopped";
    }

    /**
     * Get current memory pressure status.
     */
    @GetMapping("/pressure-status")
    public MemoryPressureService.Status getStatus() {
        return memoryPressureService.getStatus();
    }
}
