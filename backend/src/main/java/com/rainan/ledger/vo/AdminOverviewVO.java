package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class AdminOverviewVO {

    private Long totalUsers;
    private Long todayActiveUsers;
    private Long totalRecords;
    private Long aiAdoptedUsers;
    private List<AdminCategoryShareVO> categoryShares;
}
