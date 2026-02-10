package com.fintech.trading.service;

import com.fintech.trading.dto.PortfolioSummary;
import reactor.core.publisher.Mono;

public interface ValuationService {
    Mono<PortfolioSummary> getPortfolioValuation(Long userId);
}
