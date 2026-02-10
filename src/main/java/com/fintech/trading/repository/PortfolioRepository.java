package com.fintech.trading.repository;

import com.fintech.trading.domain.Portfolio;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
public interface PortfolioRepository extends R2dbcRepository<Portfolio, Long> {

    // R2DBC doesn't support pessimistic locking like JPA
    // For concurrency control in reactive systems:
    // 1. Use database-level FOR UPDATE in native queries
    // 2. Use optimistic locking with @Version
    // 3. Use application-level coordination (e.g., unique constraints)

    // Option: Use native query with FOR UPDATE (PostgreSQL mode)
    @Query("SELECT * FROM PORTFOLIOS WHERE USER_ID = :userId AND ASSET_SYMBOL = :symbol FOR UPDATE")
    Mono<Portfolio> findByUserIdAndSymbolForUpdate(Long userId, String symbol);

    @Query("SELECT * FROM PORTFOLIOS WHERE USER_ID = :userId")
    Flux<Portfolio> findByUserId(Long userId);

    // Alternative: Simple find without locking (application handles conflicts)
    @Query("SELECT * FROM PORTFOLIOS WHERE USER_ID = :userId AND ASSET_SYMBOL = :assetSymbol")
    Mono<Portfolio> findByUserIdAndAssetSymbol(Long userId, String assetSymbol);
}
