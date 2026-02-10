package com.fintech.trading.service;

import com.fintech.trading.dto.OrderRequest;
import reactor.core.publisher.Mono;

public interface ExecutionService {
    Mono<String> executeMarketOrder(OrderRequest request);
}
