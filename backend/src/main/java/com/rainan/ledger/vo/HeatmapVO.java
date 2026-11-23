package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class HeatmapVO {

    private String month;
    private Integer zeroExpenseDays;
    private List<DailyAmountVO> dailyList;
}
