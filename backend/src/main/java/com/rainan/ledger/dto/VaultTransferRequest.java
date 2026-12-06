package com.rainan.ledger.dto;

import lombok.Data;

@Data
public class VaultTransferRequest {

    /**
     * 要转入结余的月份 YYYY-MM，为空默认上月。
     */
    private String month;

    /**
     * 转入的目标 ID，为空默认该用户第一个进行中的目标。
     */
    private Long goalId;
}
