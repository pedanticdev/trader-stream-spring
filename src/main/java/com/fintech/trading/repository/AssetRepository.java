package com.fintech.trading.repository;

import com.fintech.trading.domain.Asset;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
public interface AssetRepository extends R2dbcRepository<Asset, String> {

    // findAll is inherited and returns Flux<Asset>
    // findById is inherited and returns Mono<Asset>

    @Query("SELECT * FROM ASSETS WHERE SYMBOL = :symbol")
    Mono<Asset> findBySymbol(String symbol);
}
