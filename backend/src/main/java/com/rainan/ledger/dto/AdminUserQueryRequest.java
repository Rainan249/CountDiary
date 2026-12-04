package com.rainan.ledger.dto;

import lombok.Data;

@Data
public class AdminUserQueryRequest {

    private Integer page = 1;
    private Integer size = 10;

    /**
     * 用户名 / 昵称模糊匹配
     */
    private String keyword;

    /**
     * 1-正常，0-已禁用；null 表示全部
     */
    private Integer status;

    /**
     * 是否已配置 AI Key；null 表示全部
     */
    private Boolean hasAi;

    /**
     * lastActiveAt / activeDays / streakDays
     */
    private String sortBy = "lastActiveAt";

    /**
     * asc / desc
     */
    private String sortOrder = "desc";
}
