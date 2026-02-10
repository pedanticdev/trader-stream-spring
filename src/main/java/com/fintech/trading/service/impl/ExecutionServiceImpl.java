package com.fintech.trading.service.impl;

import com.fintech.trading.domain.Asset;
import com.fintech.trading.domain.Portfolio;
import com.fintech.trading.dto.OrderRequest;
import com.fintech.trading.exception.InsufficientFundsException;
import com.fintech.trading.repository.AssetRepository;
import com.fintech.trading.repository.PortfolioRepository;
import com.fintech.trading.service.ExecutionService;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.Locale;

@Service
public class ExecutionServiceImpl implements ExecutionService {

    private final PortfolioRepository portfolioRepository;
    private final AssetRepository assetRepository;
    private final MessageSource messageSource;

    public ExecutionServiceImpl(PortfolioRepository portfolioRepository,
                                AssetRepository assetRepository,
                                MessageSource messageSource) {
        this.portfolioRepository = portfolioRepository;
        this.assetRepository = assetRepository;
        this.messageSource = messageSource;
    }

    @Override
    @Transactional
    public Mono<String> executeMarketOrder(OrderRequest request) {
        return executeMarketOrderInternal(request)
                .contextWrite(ctx -> {
                    // For reactive transactions, we can set the locale in context
                    return ctx.put(Locale.class, LocaleContextHolder.getLocale());
                });
    }

    private Mono<String> executeMarketOrderInternal(OrderRequest request) {
        // 1. Fetch Asset Price (e.g., Get BTC Price)
        return assetRepository.findById(request.getSymbol())
                .switchIfEmpty(Mono.error(() -> new RuntimeException("Asset not found: " + request.getSymbol())))
                .flatMap(assetToBuy -> {
                    BigDecimal pricePerUnit = assetToBuy.getPrice();
                    BigDecimal requiredAmount = pricePerUnit.multiply(request.getQuantity());

                    // 2. Lock Wallet (USD) - using FOR UPDATE query
                    return portfolioRepository.findByUserIdAndSymbolForUpdate(request.getUserId(), request.getPayWith())
                            .switchIfEmpty(Mono.error(() -> new InsufficientFundsException("Wallet not found: " + request.getPayWith())))
                            .flatMap(wallet -> {
                                // 3. Validate Funds
                                if (wallet.getQuantity().compareTo(requiredAmount) < 0) {
                                    return Mono.error(new InsufficientFundsException(wallet.getQuantity().toString()));
                                }

                                // 4. Deduct Cost (USD)
                                wallet.setQuantity(wallet.getQuantity().subtract(requiredAmount));
                                return portfolioRepository.save(wallet)
                                        .flatMap(savedWallet -> {
                                            // 5. Credit Asset (BTC)
                                            return portfolioRepository.findByUserIdAndSymbolForUpdate(request.getUserId(), request.getSymbol())
                                                    .defaultIfEmpty(new Portfolio())
                                                    .flatMap(targetAsset -> {
                                                        if (targetAsset.getId() == null) {
                                                            targetAsset.setUserId(request.getUserId());
                                                            targetAsset.setAssetSymbol(request.getSymbol());
                                                            targetAsset.setQuantity(BigDecimal.ZERO);
                                                        }

                                                        targetAsset.setQuantity(targetAsset.getQuantity().add(request.getQuantity()));
                                                        return portfolioRepository.save(targetAsset);
                                                    });
                                        });
                            })
                            .thenReturn(assetToBuy); // Pass asset for message generation
                })
                .map(assetToBuy -> messageSource.getMessage(
                        "trade.order.filled",
                        new Object[]{request.getSymbol()},
                        LocaleContextHolder.getLocale()
                ))
                .onErrorResume(e -> {
                    // Handle transaction rollback automatically by reactive transaction manager
                    return Mono.error(e);
                });
    }
}
