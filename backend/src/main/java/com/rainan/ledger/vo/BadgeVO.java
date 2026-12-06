package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class BadgeVO {

    private String code;
    private String name;
    private String description;
    private String icon;
    private Boolean unlocked;
    /**
     * 当前进度，单位见 unit
     */
    private BigDecimal progress;
    /**
     * 解锁目标，单位见 unit
     */
    private BigDecimal target;
    /**
     * 进度单位：天 / 笔 / 元
     */
    private String unit;
}
