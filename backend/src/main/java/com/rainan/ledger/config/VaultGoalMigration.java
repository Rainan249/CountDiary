package com.rainan.ledger.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.entity.BizVaultGoal;
import com.rainan.ledger.entity.BizVaultRecord;
import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.mapper.BizVaultGoalMapper;
import com.rainan.ledger.mapper.BizVaultRecordMapper;
import com.rainan.ledger.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * 单目标小金库 -> 多目标小金库的一次性数据迁移。
 * 幂等：迁移后不再存在 goal_id 为空的历史流水，已有目标的用户不会重复创建默认目标。
 */
@Slf4j
@Component
@Order(3)
@RequiredArgsConstructor
public class VaultGoalMigration implements ApplicationRunner {

    private static final String DEFAULT_GOAL_NAME = "心愿目标";
    private static final BigDecimal DEFAULT_GOAL = new BigDecimal("1000.00");

    private final SysUserMapper userMapper;
    private final BizVaultGoalMapper goalMapper;
    private final BizVaultRecordMapper vaultMapper;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<SysUser> users = userMapper.selectList(null);
        int createdGoals = 0;
        int attachedRecords = 0;
        for (SysUser user : users) {
            List<BizVaultGoal> goals = goalsOf(user.getId());
            Long orphanCount = countOrphanRecords(user.getId());
            if (goals.isEmpty()) {
                goals = List.of(createDefaultGoal(user));
                createdGoals++;
            }
            if (orphanCount != null && orphanCount > 0) {
                attachedRecords += vaultMapper.update(null, Wrappers.<BizVaultRecord>lambdaUpdate()
                        .eq(BizVaultRecord::getUserId, user.getId())
                        .isNull(BizVaultRecord::getGoalId)
                        .set(BizVaultRecord::getGoalId, goals.get(0).getId()));
            }
        }
        if (createdGoals > 0 || attachedRecords > 0) {
            log.info("Vault goal migration: created {} default goal(s), attached {} historical record(s)",
                    createdGoals, attachedRecords);
        }
    }

    private List<BizVaultGoal> goalsOf(Long userId) {
        return goalMapper.selectList(Wrappers.<BizVaultGoal>lambdaQuery()
                .eq(BizVaultGoal::getUserId, userId)
                .orderByAsc(BizVaultGoal::getSortOrder)
                .orderByAsc(BizVaultGoal::getId));
    }

    private Long countOrphanRecords(Long userId) {
        return vaultMapper.selectCount(Wrappers.<BizVaultRecord>lambdaQuery()
                .eq(BizVaultRecord::getUserId, userId)
                .isNull(BizVaultRecord::getGoalId));
    }

    private BizVaultGoal createDefaultGoal(SysUser user) {
        BigDecimal target = user.getVaultGoal() == null
                ? LedgerMath.money(DEFAULT_GOAL)
                : LedgerMath.money(user.getVaultGoal());
        if (target.signum() <= 0) {
            target = LedgerMath.money(DEFAULT_GOAL);
        }
        BizVaultGoal goal = new BizVaultGoal();
        goal.setUserId(user.getId());
        goal.setName(DEFAULT_GOAL_NAME);
        goal.setTargetAmount(target);
        goal.setSortOrder(0);
        goal.setStatus(1);
        goalMapper.insert(goal);
        return goal;
    }
}
