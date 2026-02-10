package com.fintech.trading.service.impl;

import com.fintech.trading.domain.Asset;
import com.fintech.trading.domain.Portfolio;
import com.fintech.trading.dto.PortfolioSummary;
import com.fintech.trading.repository.AssetRepository;
import com.fintech.trading.repository.PortfolioRepository;
import com.fintech.trading.service.ValuationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@Service
public class ValuationServiceImpl implements ValuationService {

    private final PortfolioRepository portfolioRepository;
    private final AssetRepository assetRepository;

    public ValuationServiceImpl(PortfolioRepository portfolioRepository, AssetRepository assetRepository) {
        this.portfolioRepository = portfolioRepository;
        this.assetRepository = assetRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Mono<PortfolioSummary> getPortfolioValuation(Long userId) {
        return portfolioRepository.findByUserId(userId)
                .collectMap(
                        portfolio -> portfolio.getAssetSymbol(),
                        portfolio -> portfolio
                )
                .flatMap(portfolios -> {
                    // For each portfolio entry, fetch the asset price and calculate value
                    return Flux.fromIterable(portfolios.entrySet())
                            .flatMap(entry -> {
                                Portfolio p = entry.getValue();
                                return assetRepository.findById(p.getAssetSymbol())
                                        .map(asset -> {
                                            BigDecimal price = (asset != null) ? asset.getPrice() : BigDecimal.ZERO;
                                            BigDecimal value = p.getQuantity().multiply(price);
                                            return Map.entry(p.getAssetSymbol(), value);
                                        })
                                        .defaultIfEmpty(Map.entry(p.getAssetSymbol(), BigDecimal.ZERO));
                            })
                            .collectMap(
                                    Map.Entry::getKey,
                                    Map.Entry::getValue
                            )
                            .map(values -> {
                                BigDecimal totalValue = values.values().stream()
                                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                                Map<String, BigDecimal> distribution = new HashMap<>();
                                portfolios.forEach((symbol, p) -> distribution.put(symbol, p.getQuantity()));

                                return new PortfolioSummary(userId, totalValue, distribution);
                            });
                });
    }
}
