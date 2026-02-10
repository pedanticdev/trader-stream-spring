package com.fintech.trading.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;
import lombok.Data;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Table("ASSETS")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Asset {

    @Id
    @Column("SYMBOL")
    private String symbol; // e.g., "BTC", "USD"

    @Column("PRICE")
    private BigDecimal price;

    // Versioning for Optimistic Locking
    @Version
    @Column("VERSION")
    private Long version;
}
