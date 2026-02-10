package com.fintech.trading.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;
import lombok.Data;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Table("PORTFOLIOS")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Portfolio {

    @Id
    @Column("ID")
    private Long id;

    @Column("USER_ID")
    private Long userId;

    @Column("ASSET_SYMBOL")
    private String assetSymbol;

    @Column("QUANTITY")
    private BigDecimal quantity;
}
