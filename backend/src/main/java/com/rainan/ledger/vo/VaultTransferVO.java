package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class VaultTransferVO {

    private Long recordId;
    private String month;
    private BigDecimal amount;
}
