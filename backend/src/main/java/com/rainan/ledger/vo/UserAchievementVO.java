package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
public class UserAchievementVO {

    private Integer activeDays;
    private Integer streakDays;
    private LocalDateTime lastActiveAt;
    private Long totalRecords;
    private List<BadgeVO> badges;
}
