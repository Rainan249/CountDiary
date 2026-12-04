package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 全站分类聚合占比：只暴露占比与笔数，严禁携带任何金额。
 */
@Data
@AllArgsConstructor
public class AdminCategoryShareVO {

    private String categoryName;
    private String icon;
    private String color;

    /**
     * 金额占比，保留 1 位小数
     */
    private Double percentage;

    /**
     * 该分类全站记账笔数
     */
    private Long recordCount;
}
