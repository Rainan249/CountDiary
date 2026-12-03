package com.rainan.ledger.dto;

import lombok.Data;

@Data
public class VaultTransferRequest {

    /**
     * 要转入结余的月份 YYYY-MM，为空默认上月。
     */
    private String month;
}
