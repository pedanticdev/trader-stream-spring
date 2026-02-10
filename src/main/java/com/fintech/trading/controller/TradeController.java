package com.fintech.trading.controller;

import com.fintech.trading.dto.OrderRequest;
import com.fintech.trading.dto.PortfolioSummary;
import com.fintech.trading.service.ExecutionService;
import com.fintech.trading.service.ValuationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/trading")
public class TradeController {

    private final ExecutionService executionService;
    private final ValuationService valuationService;

    public TradeController(ExecutionService executionService, ValuationService valuationService) {
        this.executionService = executionService;
        this.valuationService = valuationService;
    }

    @PostMapping("/execute")
    public Mono<ResponseEntity<String>> executeOrder(@RequestBody OrderRequest request) {
        // WebFlux returns Mono directly - Spring handles async response automatically
        return executionService.executeMarketOrder(request)
                .map(ResponseEntity::ok)
                .onErrorResume(e -> Mono.just(ResponseEntity.badRequest().body(e.getMessage())));
    }

    @GetMapping("/portfolio/{userId}")
    public Mono<PortfolioSummary> getPortfolio(@PathVariable Long userId) {
        // WebFlux automatically handles Mono return types
        return valuationService.getPortfolioValuation(userId);
    }
}
