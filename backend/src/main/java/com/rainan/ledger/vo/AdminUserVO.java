package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理员视角的脱敏用户画像：不含密码、密钥、具体金额与账单明细。
 */
@Data
@AllArgsConstructor
public class AdminUserVO {

    private Long id;
    private String username;
    private String nickname;
    private Integer role;
    private Integer status;
    private Long recordCount;
    private Integer activeDays;
    private Integer streakDays;
    private Boolean hasAiConfig;
    private Boolean hasVaultGoal;

    /**
     * NORMAL-额度正常，OVER-已超支，UNSET-未设置
     */
    private String budgetStatus;
    private Boolean defaultPassword;

    private LocalDateTime lastActiveAt;
    private LocalDateTime createdAt;
}
