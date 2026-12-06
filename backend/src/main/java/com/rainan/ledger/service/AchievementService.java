package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.mapper.SysUserMapper;
import com.rainan.ledger.vo.BadgeVO;
import com.rainan.ledger.vo.UserAchievementVO;
import com.rainan.ledger.vo.VaultGoalVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/**
 * 连续记账打卡与成就徽章。
 * 徽章规则全部在服务端计算，前端只负责展示。
 */
@Service
@RequiredArgsConstructor
public class AchievementService {

    private static final BigDecimal DEFAULT_GOAL = new BigDecimal("1000.00");
    private static final BigDecimal STREAK_7 = BigDecimal.valueOf(7);
    private static final BigDecimal STREAK_30 = BigDecimal.valueOf(30);
    private static final BigDecimal RECORDS_100 = BigDecimal.valueOf(100);

    private final SysUserMapper userMapper;
    private final BizRecordMapper recordMapper;
    private final VaultService vaultService;

    public UserAchievementVO getUserAchievements() {
        Long userId = UserContext.requireCurrentUserId();
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(401, "登录状态已失效，请重新登录");
        }

        int activeDays = user.getActiveDays() == null ? 0 : user.getActiveDays();
        int streakDays = user.getStreakDays() == null ? 0 : user.getStreakDays();
        Long totalRecords = recordMapper.selectCount(Wrappers.<BizRecord>lambdaQuery()
                .eq(BizRecord::getUserId, userId)
                .eq(BizRecord::getType, 1));

        BigDecimal totalBalance = LedgerMath.zero();
        BigDecimal totalTarget = LedgerMath.zero();
        boolean anyGoalCompleted = false;
        List<VaultGoalVO> vaultGoals = vaultService.listGoals(userId);
        for (VaultGoalVO goal : vaultGoals) {
            totalBalance = totalBalance.add(goal.getBalance());
            totalTarget = totalTarget.add(goal.getTargetAmount());
            if (goal.getTargetAmount().signum() > 0
                    && goal.getBalance().compareTo(goal.getTargetAmount()) >= 0) {
                anyGoalCompleted = true;
            }
        }
        totalBalance = LedgerMath.money(totalBalance);
        totalTarget = LedgerMath.money(totalTarget);
        if (totalTarget.signum() <= 0) {
            totalTarget = LedgerMath.money(DEFAULT_GOAL);
        }

        List<BadgeVO> badges = List.of(
                badge("FIRST_CHECKIN", "初次打卡", "首次登录或记账即解锁", "spark",
                        activeDays, BigDecimal.ONE, "天"),
                badge("STREAK_7", "七日同行", "连续记账满 7 天", "flame",
                        streakDays, STREAK_7, "天"),
                badge("STREAK_30", "月度坚持", "连续记账满 30 天", "calendar-check",
                        streakDays, STREAK_30, "天"),
                badge("RECORDS_100", "百笔记录", "累计记账满 100 笔", "notebook",
                        totalRecords == null ? 0 : totalRecords, RECORDS_100, "笔"),
                badge("VAULT_GOAL", "心愿达成", "任一目标余额首次达到其目标金额", "vault",
                        anyGoalCompleted, totalBalance, totalTarget, "元"));

        return new UserAchievementVO(activeDays, streakDays, user.getLastActiveAt(), totalRecords, badges);
    }

    private BadgeVO badge(String code, String name, String description, String icon,
                          long progress, BigDecimal target, String unit) {
        return badge(code, name, description, icon, BigDecimal.valueOf(progress), target, unit);
    }

    private BadgeVO badge(String code, String name, String description, String icon,
                          BigDecimal progress, BigDecimal target, String unit) {
        BigDecimal safeProgress = progress == null ? LedgerMath.zero() : LedgerMath.money(progress);
        boolean unlocked = safeProgress.compareTo(target) >= 0;
        return new BadgeVO(code, name, description, icon, unlocked, safeProgress, target, unit);
    }

    private BadgeVO badge(String code, String name, String description, String icon,
                          boolean unlocked, BigDecimal progress, BigDecimal target, String unit) {
        BigDecimal safeProgress = progress == null ? LedgerMath.zero() : LedgerMath.money(progress);
        return new BadgeVO(code, name, description, icon, unlocked, safeProgress, target, unit);
    }
}
