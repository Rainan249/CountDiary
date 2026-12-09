package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.VaultGoalCreateRequest;
import com.rainan.ledger.dto.VaultGoalUpdateRequest;
import com.rainan.ledger.dto.VaultRecordSaveRequest;
import com.rainan.ledger.entity.BizBudget;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.entity.BizVaultGoal;
import com.rainan.ledger.entity.BizVaultRecord;
import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.mapper.BizBudgetMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.mapper.BizVaultGoalMapper;
import com.rainan.ledger.mapper.BizVaultRecordMapper;
import com.rainan.ledger.mapper.SysUserMapper;
import com.rainan.ledger.vo.VaultGoalVO;
import com.rainan.ledger.vo.VaultRecordVO;
import com.rainan.ledger.vo.VaultSummaryVO;
import com.rainan.ledger.vo.VaultTransferVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 小金库：生活费之外的专项攒钱账户，与日常消费流水物理隔离。
 * 每个心愿目标对应一个子账本，流水通过 goal_id 归属；余额与结余全部使用 BigDecimal 计算。
 */
@Service
@RequiredArgsConstructor
public class VaultService {

    public static final String TAG_SURPLUS = "月末结余转入";
    public static final String TAG_WITHDRAW = "心愿支取";
    public static final String DEFAULT_GOAL_NAME = "心愿目标";
    private static final Set<String> DEPOSIT_TAGS = Set.of("兼职奖学金", TAG_SURPLUS, "红包回血", "其他存入");
    private static final BigDecimal DEFAULT_GOAL = new BigDecimal("1000.00");
    private static final int GOAL_ACTIVE = 1;
    private static final int GOAL_ARCHIVED = 2;
    private static final int RECENT_LIMIT = 10;

    private final BizVaultRecordMapper vaultMapper;
    private final BizVaultGoalMapper goalMapper;
    private final BizBudgetMapper budgetMapper;
    private final BizRecordMapper recordMapper;
    private final SysUserMapper userMapper;
    private final ConcurrentHashMap<Long, Object> userLocks = new ConcurrentHashMap<>();

    public VaultSummaryVO summary() {
        return summary(UserContext.requireCurrentUserId());
    }

    public VaultSummaryVO summary(Long userId) {
        List<BizVaultRecord> records = selectRecords(userId);
        List<VaultGoalVO> goals = listGoals(userId, records);

        BigDecimal totalBalance = LedgerMath.zero();
        BigDecimal goalAmount = LedgerMath.zero();
        Map<Long, String> goalNames = new LinkedHashMap<>();
        for (VaultGoalVO goal : goals) {
            totalBalance = totalBalance.add(goal.getBalance());
            goalAmount = goalAmount.add(goal.getTargetAmount());
            goalNames.put(goal.getId(), goal.getName());
        }
        Long fallbackGoalId = goals.isEmpty() ? null : goals.get(0).getId();
        List<VaultRecordVO> recent = new ArrayList<>(RECENT_LIMIT);
        for (BizVaultRecord record : records) {
            if (recent.size() >= RECENT_LIMIT) {
                break;
            }
            Long goalId = record.getGoalId() == null ? fallbackGoalId : record.getGoalId();
            recent.add(VaultRecordVO.from(record, goalId, goalNames.get(goalId)));
        }

        totalBalance = LedgerMath.money(totalBalance);
        goalAmount = LedgerMath.money(goalAmount);
        YearMonth lastMonth = YearMonth.now().minusMonths(1);
        return new VaultSummaryVO(
                totalBalance,
                goalAmount,
                LedgerMath.percent(totalBalance.max(LedgerMath.zero()), goalAmount),
                lastMonth.toString(),
                monthSurplus(userId, lastMonth),
                goals,
                recent);
    }

    /**
     * 目标总览：一次查询取出该用户全部流水，在 Java 层按 goal_id 聚合余额与笔数。
     * 用户没有任何目标时自动补一个默认目标，保证历史流水始终有归属。
     */
    public List<VaultGoalVO> listGoals(Long userId) {
        return listGoals(userId, selectRecords(userId));
    }

    private List<VaultGoalVO> listGoals(Long userId, List<BizVaultRecord> preloadedRecords) {
        List<BizVaultGoal> goals = selectGoals(userId);
        if (goals.isEmpty()) {
            synchronized (userLock(userId)) {
                goals = selectGoals(userId);
                if (goals.isEmpty()) {
                    goals = List.of(createDefaultGoal(userId, legacyGoalAmount(userId)));
                }
            }
        }
        Long fallbackGoalId = goals.get(0).getId();
        Map<Long, BigDecimal> balances = new HashMap<>();
        Map<Long, Long> counts = new HashMap<>();
        for (BizVaultRecord record : preloadedRecords) {
            Long goalId = record.getGoalId() == null ? fallbackGoalId : record.getGoalId();
            BigDecimal amount = LedgerMath.money(record.getAmount());
            BigDecimal delta = record.getType() != null && record.getType() == 2
                    ? amount.negate()
                    : amount;
            balances.merge(goalId, delta, BigDecimal::add);
            counts.merge(goalId, 1L, Long::sum);
        }

        List<VaultGoalVO> result = new ArrayList<>(goals.size());
        for (BizVaultGoal goal : goals) {
            BigDecimal balance = LedgerMath.money(balances.getOrDefault(goal.getId(), LedgerMath.zero()));
            BigDecimal target = LedgerMath.money(goal.getTargetAmount());
            BigDecimal remaining = target.subtract(balance);
            if (remaining.signum() < 0) {
                remaining = LedgerMath.zero();
            }
            result.add(new VaultGoalVO(
                    goal.getId(),
                    goal.getName(),
                    target,
                    balance,
                    LedgerMath.percent(balance.max(LedgerMath.zero()), target),
                    remaining,
                    counts.getOrDefault(goal.getId(), 0L),
                    goal.getIcon(),
                    goal.getColor(),
                    goal.getStatus() == null ? GOAL_ACTIVE : goal.getStatus()));
        }
        return result;
    }

    @Transactional
    public Long createGoal(VaultGoalCreateRequest request) {
        Long userId = UserContext.requireCurrentUserId();
        String name = normalizeGoalName(request.getName());
        BigDecimal target = normalizeGoalAmount(request.getTargetAmount());

        synchronized (userLock(userId)) {
            int nextSortOrder = selectGoals(userId).stream()
                    .map(BizVaultGoal::getSortOrder)
                    .filter(Objects::nonNull)
                    .mapToInt(Integer::intValue)
                    .max()
                    .orElse(-1) + 1;

            BizVaultGoal goal = new BizVaultGoal();
            goal.setUserId(userId);
            goal.setName(name);
            goal.setTargetAmount(target);
            goal.setIcon(trimToNull(request.getIcon()));
            goal.setColor(trimToNull(request.getColor()));
            goal.setSortOrder(nextSortOrder);
            goal.setStatus(GOAL_ACTIVE);
            goalMapper.insert(goal);
            return goal.getId();
        }
    }

    @Transactional
    public void updateGoal(Long id, VaultGoalUpdateRequest request) {
        if (request == null || (request.getName() == null
                && request.getTargetAmount() == null
                && request.getIcon() == null
                && request.getColor() == null
                && request.getStatus() == null)) {
            throw new BusinessException(400, "至少需要提供一项要修改的内容");
        }
        Long userId = UserContext.requireCurrentUserId();
        synchronized (userLock(userId)) {
            BizVaultGoal goal = requireGoal(id, userId);
            if (request.getName() != null) {
                goal.setName(normalizeGoalName(request.getName()));
            }
            if (request.getTargetAmount() != null) {
                goal.setTargetAmount(normalizeGoalAmount(request.getTargetAmount()));
            }
            if (request.getIcon() != null) {
                goal.setIcon(trimToNull(request.getIcon()));
            }
            if (request.getColor() != null) {
                goal.setColor(trimToNull(request.getColor()));
            }
            if (request.getStatus() != null) {
                goal.setStatus(request.getStatus());
            }
            goalMapper.updateById(goal);
        }
    }

    @Transactional
    public void deleteGoal(Long id) {
        Long userId = UserContext.requireCurrentUserId();
        synchronized (userLock(userId)) {
            BizVaultGoal goal = requireGoal(id, userId);
            Long count = vaultMapper.selectCount(Wrappers.<BizVaultRecord>lambdaQuery()
                    .eq(BizVaultRecord::getUserId, userId)
                    .eq(BizVaultRecord::getGoalId, id));
            if (count != null && count > 0) {
                throw new BusinessException(400,
                        "「" + goal.getName() + "」下已有 " + count + " 笔流水，请先清空流水或改为归档");
            }
            goalMapper.deleteById(id);
        }
    }

    /**
     * 结余转入或 AI 存钱时解析目标：优先按名称匹配进行中的目标，否则回退到第一个进行中的目标；
     * 若全部目标均已归档则拒绝存入并提示恢复或新建目标。
     */
    public VaultGoalVO resolveGoal(Long userId, String goalName) {
        List<VaultGoalVO> goals = listGoals(userId);
        if (goalName != null && !goalName.isBlank()) {
            String wanted = goalName.trim();
            for (VaultGoalVO goal : goals) {
                if (goal.getName() != null
                        && goal.getName().equalsIgnoreCase(wanted)
                        && Integer.valueOf(GOAL_ACTIVE).equals(goal.getStatus())) {
                    return goal;
                }
            }
        }
        for (VaultGoalVO goal : goals) {
            if (Integer.valueOf(GOAL_ACTIVE).equals(goal.getStatus())) {
                return goal;
            }
        }
        throw new BusinessException(400, "当前所有心愿目标均已归档，请先新建或恢复一个进行中的目标");
    }

    /**
     * 保证用户至少有一个目标，返回第一个进行中的目标（没有则返回第一个）。
     */
    @Transactional
    public BizVaultGoal ensureDefaultGoal(Long userId) {
        synchronized (userLock(userId)) {
            List<BizVaultGoal> goals = selectGoals(userId);
            if (!goals.isEmpty()) {
                for (BizVaultGoal goal : goals) {
                    if (Integer.valueOf(GOAL_ACTIVE).equals(goal.getStatus())) {
                        return goal;
                    }
                }
                return goals.get(0);
            }
            return createDefaultGoal(userId, legacyGoalAmount(userId));
        }
    }

    @Transactional
    public Long create(VaultRecordSaveRequest request) {
        return create(UserContext.requireCurrentUserId(), request);
    }

    @Transactional
    public Long create(Long userId, VaultRecordSaveRequest request) {
        Long goalId = request.getGoalId();
        if (goalId == null) {
            throw new BusinessException(400, "请选择流水所属的心愿目标");
        }
        int type = request.getType() == null ? 0 : request.getType();
        if (type != 1 && type != 2) {
            throw new BusinessException(400, "小金库类型仅支持 1（存入）或 2（取出）");
        }
        String sourceTag = normalizeTag(type, request.getSourceTag());
        BigDecimal amount = LedgerMath.money(request.getAmount());
        if (amount.signum() <= 0) {
            throw new BusinessException(400, "金额必须大于 0");
        }

        synchronized (userLock(userId)) {
            BizVaultGoal goal = requireGoal(goalId, userId);
            if (type == 1 && Integer.valueOf(GOAL_ARCHIVED).equals(goal.getStatus())) {
                throw new BusinessException(400, "「" + goal.getName() + "」已归档，不能继续存入");
            }
            if (type == 2 && amount.compareTo(balanceOf(userId, goalId)) > 0) {
                throw new BusinessException(400, "「" + goal.getName() + "」余额不足，无法取出");
            }

            BizVaultRecord record = new BizVaultRecord();
            record.setUserId(userId);
            record.setGoalId(goalId);
            record.setType(type);
            record.setSourceTag(sourceTag);
            record.setAmount(amount);
            record.setRecordDate(request.getRecordDate() == null ? LocalDate.now() : request.getRecordDate());
            record.setRemark(request.getRemark() == null ? "" : request.getRemark());
            vaultMapper.insert(record);
            return record.getId();
        }
    }

    @Transactional
    public void delete(Long id) {
        Long userId = UserContext.requireCurrentUserId();
        synchronized (userLock(userId)) {
            BizVaultRecord record = vaultMapper.selectById(id);
            if (record == null) {
                throw new BusinessException(400, "小金库记录不存在");
            }
            if (!record.getUserId().equals(userId)) {
                throw new BusinessException(403, "无权操作该小金库记录");
            }
            if (record.getType() != null && record.getType() == 1) {
                BigDecimal currentBalance = balanceOf(userId, record.getGoalId());
                if (currentBalance.subtract(LedgerMath.money(record.getAmount())).signum() < 0) {
                    throw new BusinessException(400, "删除该存入记录将导致目标余额不足，请先删除对应取出记录");
                }
            }
            vaultMapper.deleteById(id);
        }
    }

    /**
     * 兼容旧版单目标接口：更新用户第一个目标的金额，并同步 sys_user.vault_goal。
     */
    @Deprecated
    @Transactional
    public void setGoal(BigDecimal goalAmount) {
        BigDecimal goalValue = LedgerMath.money(goalAmount);
        if (goalValue.signum() <= 0) {
            throw new BusinessException(400, "心愿目标金额必须大于 0");
        }
        Long userId = UserContext.requireCurrentUserId();
        synchronized (userLock(userId)) {
            SysUser user = userMapper.selectById(userId);
            if (user == null) {
                throw new BusinessException(401, "未登录或登录已过期");
            }
            BizVaultGoal goal = ensureDefaultGoal(userId);
            goal.setTargetAmount(goalValue);
            goalMapper.updateById(goal);
            user.setVaultGoal(goalValue);
            userMapper.updateById(user);
        }
    }

    @Transactional
    public VaultTransferVO transferSurplus(String monthText, Long goalId) {
        Long userId = UserContext.requireCurrentUserId();
        YearMonth month = monthText == null || monthText.isBlank()
                ? YearMonth.now().minusMonths(1)
                : LedgerMath.parseMonth(monthText);
        if (!month.isBefore(YearMonth.now())) {
            throw new BusinessException(400, "只能转入已结束月份的生活费结余");
        }

        synchronized (userLock(userId)) {
            BizVaultGoal goal = goalId == null
                    ? ensureDefaultGoal(userId)
                    : requireGoal(goalId, userId);
            if (Integer.valueOf(GOAL_ARCHIVED).equals(goal.getStatus())) {
                if (goalId == null) {
                    throw new BusinessException(400, "当前所有心愿目标均已归档，请先新建或恢复一个进行中的目标");
                }
                throw new BusinessException(400, "「" + goal.getName() + "」已归档，不能转入结余");
            }
            if (hasTransfer(userId, month)) {
                throw new BusinessException(400, "该月结余已转入小金库，请勿重复操作");
            }
            BizBudget budget = findBudget(userId, month);
            if (budget == null) {
                throw new BusinessException(400, "该月未设置生活费额度，无法计算结余");
            }
            BigDecimal surplus = LedgerMath.money(budget.getAmount()).subtract(sumExpense(userId, month));
            if (surplus.signum() <= 0) {
                throw new BusinessException(400, "该月没有可转入的生活费结余");
            }

            BizVaultRecord record = new BizVaultRecord();
            record.setUserId(userId);
            record.setGoalId(goal.getId());
            record.setType(1);
            record.setSourceTag(TAG_SURPLUS);
            record.setAmount(surplus);
            record.setRecordDate(LocalDate.now());
            record.setTransferMonth(month.toString());
            record.setRemark(month + " 生活费结余转入");
            try {
                vaultMapper.insert(record);
            } catch (DataIntegrityViolationException e) {
                throw new BusinessException(400, "该月结余已转入小金库，请勿重复操作");
            }
            return new VaultTransferVO(record.getId(), month.toString(), surplus);
        }
    }

    public BigDecimal balanceOf(Long userId) {
        return balanceOf(selectRecords(userId));
    }

    public BigDecimal balanceOf(Long userId, Long goalId) {
        if (goalId == null) {
            return balanceOf(userId);
        }
        List<BizVaultRecord> records = vaultMapper.selectList(Wrappers.<BizVaultRecord>lambdaQuery()
                .eq(BizVaultRecord::getUserId, userId)
                .eq(BizVaultRecord::getGoalId, goalId));
        return balanceOf(records);
    }

    private Object userLock(Long userId) {
        return userLocks.computeIfAbsent(userId, ignored -> new Object());
    }

    private BigDecimal balanceOf(List<BizVaultRecord> records) {
        BigDecimal balance = LedgerMath.zero();
        for (BizVaultRecord record : records) {
            BigDecimal amount = LedgerMath.money(record.getAmount());
            balance = record.getType() != null && record.getType() == 2
                    ? balance.subtract(amount)
                    : balance.add(amount);
        }
        return LedgerMath.money(balance);
    }

    private BizVaultGoal createDefaultGoal(Long userId, BigDecimal targetAmount) {
        BizVaultGoal goal = new BizVaultGoal();
        goal.setUserId(userId);
        goal.setName(DEFAULT_GOAL_NAME);
        goal.setTargetAmount(LedgerMath.money(targetAmount));
        goal.setSortOrder(0);
        goal.setStatus(GOAL_ACTIVE);
        goalMapper.insert(goal);
        return goal;
    }

    private BizVaultGoal requireGoal(Long goalId, Long userId) {
        if (goalId == null) {
            throw new BusinessException(400, "心愿目标 ID 不能为空");
        }
        BizVaultGoal goal = goalMapper.selectById(goalId);
        if (goal == null) {
            throw new BusinessException(400, "心愿目标不存在");
        }
        if (!goal.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权操作该心愿目标");
        }
        return goal;
    }

    private List<BizVaultGoal> selectGoals(Long userId) {
        return goalMapper.selectList(Wrappers.<BizVaultGoal>lambdaQuery()
                .eq(BizVaultGoal::getUserId, userId)
                .orderByAsc(BizVaultGoal::getSortOrder)
                .orderByAsc(BizVaultGoal::getId));
    }

    private BigDecimal monthSurplus(Long userId, YearMonth month) {
        if (hasTransfer(userId, month)) {
            return LedgerMath.zero();
        }
        BizBudget budget = findBudget(userId, month);
        if (budget == null) {
            return LedgerMath.zero();
        }
        BigDecimal surplus = LedgerMath.money(budget.getAmount()).subtract(sumExpense(userId, month));
        return surplus.signum() > 0 ? LedgerMath.money(surplus) : LedgerMath.zero();
    }

    private boolean hasTransfer(Long userId, YearMonth month) {
        Long count = vaultMapper.selectCount(Wrappers.<BizVaultRecord>lambdaQuery()
                .eq(BizVaultRecord::getUserId, userId)
                .eq(BizVaultRecord::getTransferMonth, month.toString()));
        return count != null && count > 0;
    }

    private BizBudget findBudget(Long userId, YearMonth month) {
        return budgetMapper.selectOne(Wrappers.<BizBudget>lambdaQuery()
                .eq(BizBudget::getUserId, userId)
                .eq(BizBudget::getTargetMonth, month.toString()));
    }

    private BigDecimal sumExpense(Long userId, YearMonth month) {
        List<BizRecord> records = recordMapper.selectList(Wrappers.<BizRecord>lambdaQuery()
                .eq(BizRecord::getUserId, userId)
                .eq(BizRecord::getType, 1)
                .ge(BizRecord::getRecordDate, month.atDay(1))
                .le(BizRecord::getRecordDate, month.atEndOfMonth()));
        BigDecimal total = LedgerMath.zero();
        for (BizRecord record : records) {
            total = total.add(LedgerMath.money(record.getAmount()));
        }
        return LedgerMath.money(total);
    }

    private List<BizVaultRecord> selectRecords(Long userId) {
        return vaultMapper.selectList(Wrappers.<BizVaultRecord>lambdaQuery()
                .eq(BizVaultRecord::getUserId, userId)
                .orderByDesc(BizVaultRecord::getRecordDate)
                .orderByDesc(BizVaultRecord::getId));
    }

    private BigDecimal legacyGoalAmount(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || user.getVaultGoal() == null) {
            return LedgerMath.money(DEFAULT_GOAL);
        }
        BigDecimal goal = LedgerMath.money(user.getVaultGoal());
        return goal.signum() > 0 ? goal : LedgerMath.money(DEFAULT_GOAL);
    }

    private String normalizeGoalName(String name) {
        String value = name == null ? "" : name.trim();
        if (value.isEmpty()) {
            throw new BusinessException(400, "目标名称不能为空");
        }
        if (value.length() > 32) {
            throw new BusinessException(400, "目标名称最长 32 个字符");
        }
        return value;
    }

    private BigDecimal normalizeGoalAmount(BigDecimal amount) {
        BigDecimal value = LedgerMath.money(amount);
        if (value.signum() <= 0) {
            throw new BusinessException(400, "目标金额必须大于 0");
        }
        return value;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeTag(int type, String sourceTag) {
        String tag = sourceTag == null || sourceTag.isBlank()
                ? (type == 2 ? TAG_WITHDRAW : "其他存入")
                : sourceTag.trim();
        if (type == 2) {
            if (!TAG_WITHDRAW.equals(tag)) {
                throw new BusinessException(400, "取出记录的来源标签只能为「" + TAG_WITHDRAW + "」");
            }
            return tag;
        }
        if (!DEPOSIT_TAGS.contains(tag)) {
            throw new BusinessException(400, "存入记录的来源标签仅支持：兼职奖学金、月末结余转入、红包回血、其他存入");
        }
        return tag;
    }
}
