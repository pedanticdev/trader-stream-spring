package com.fintech.trading.controller;

import com.fintech.trading.dto.StressTestRequest;
import com.fintech.trading.dto.StressTestStatus;
import com.fintech.trading.service.StressTestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

/**
 * REST controller for stress test management.
 *
 * <p>Provides endpoints to start, stop, and monitor stress tests.
 * All operations are non-blocking and return reactive types.</p>
 */
@RestController
@RequestMapping("/stress-test")
public class StressTestController {

    private final StressTestService stressTestService;

    public StressTestController(StressTestService stressTestService) {
        this.stressTestService = stressTestService;
    }

    /**
     * Start a new stress test.
     *
     * @param request Test configuration
     * @return Initial test status
     */
    @PostMapping("/start")
    public Mono<ResponseEntity<StressTestStatus>> startTest(@Valid @RequestBody StressTestRequest request) {
        return stressTestService.startTest(request)
                .map(ResponseEntity::ok);
    }

    /**
     * Get the current stress test status.
     *
     * @return Current status
     */
    @GetMapping("/status")
    public ResponseEntity<StressTestStatus> getStatus() {
        return ResponseEntity.ok(stressTestService.getCurrentStatus());
    }

    /**
     * Cancel the currently running test.
     *
     * @return Empty response on success
     */
    @PostMapping("/cancel")
    public Mono<ResponseEntity<Void>> cancelTest() {
        return stressTestService.cancelTest()
                .then(Mono.just(ResponseEntity.ok().<Void>build()));
    }
}
