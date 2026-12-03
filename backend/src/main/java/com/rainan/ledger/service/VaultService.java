package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.VaultRecordSaveRequest;
import com.rainan.ledger.entity.BizBudget;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.entity.BizVaultRecord;
import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.mapper.BizBudgetMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.mapper.BizVaultRecordMapper;
import com.rainan.ledger.mapper.SysUserMapper;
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
import java.util.List;
import java.util.Set;

/**
 * 小金库：生活费之外的专项攒钱账户，与日常消费流水物理隔离。
 * 余额与结余全部在 Java 层使用 BigDecimal 计算。
 */
@Service
@RequiredArgsConstructor
public class VaultService {

    public static final String TAG_SURPLUS = "月末结余转入";
    public static final String TAG_WITHDRAW = "心愿支取";
    private static final Set<String> DEPOSIT_TAGS = Set.of("兼职奖学金", TAG_SURPLUS, "红包回血", "其他存入");
    private static final BigDecimal DEFAULT_GOAL = new BigDecimal("1000.00");
    private static final int RECENT_LIMIT = 10;

    private final BizVaultRecordMapper vaultMapper;
    private final BizBudgetMapper budgetMapper;
    private final BizRecordMapper recordMapper;
    private final SysUserMapper userMapper;

    public VaultSummaryVO summary() {
        return summary(UserContext.requireCurrentUserId());
    }

    public VaultSummaryVO summary(Long userId) {
        List<BizVaultRecord> records = selectRecords(userId);
        BigDecimal balance = balanceOf(records);
        BigDecimal goal = goalOf(userId);
        YearMonth lastMonth = YearMonth.now().minusMonths(1);
        List<VaultRecordVO> recent = records.stream()
                .limit(RECENT_LIMIT)
                .map(VaultRecordVO::from)
                .toList();
        return new VaultSummaryVO(
                balance,
                goal,
                LedgerMath.percent(balance.max(LedgerMath.zero()), goal),
                lastMonth.toString(),
                monthSurplus(userId, lastMonth),
                recent);
    }

    public Long create(VaultRecordSaveRequest request) {
        return create(UserContext.requireCurrentUserId(), request);
    }

    public Long create(Long userId, VaultRecordSaveRequest request) {
        int type = request.getType() == null ? 0 : request.getType();
        if (type != 1 && type != 2) {
            throw new BusinessException(400, "小金库类型仅支持 1（存入）或 2（取出）");
        }
        String sourceTag = normalizeTag(type, request.getSourceTag());
        BigDecimal amount = LedgerMath.money(request.getAmount());
        if (amount.signum() <= 0) {
            throw new BusinessException(400, "金额必须大于 0");
        }
        if (type == 2 && amount.compareTo(balanceOf(userId)) > 0) {
            throw new BusinessException(400, "小金库余额不足，无法取出");
        }

        BizVaultRecord record = new BizVaultRecord();
        record.setUserId(userId);
        record.setType(type);
        record.setSourceTag(sourceTag);
        record.setAmount(amount);
        record.setRecordDate(request.getRecordDate() == null ? LocalDate.now() : request.getRecordDate());
        record.setRemark(request.getRemark() == null ? "" : request.getRemark());
        vaultMapper.insert(record);
        return record.getId();
    }

    public void delete(Long id) {
        BizVaultRecord record = vaultMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(400, "小金库记录不存在");
        }
        if (!record.getUserId().equals(UserContext.requireCurrentUserId())) {
            throw new BusinessException(403, "无权操作该小金库记录");
        }
        vaultMapper.deleteById(id);
    }

    public void setGoal(BigDecimal goalAmount) {
        BigDecimal goal = LedgerMath.money(goalAmount);
        if (goal.signum() <= 0) {
            throw new BusinessException(400, "心愿目标金额必须大于 0");
        }
        Long userId = UserContext.requireCurrentUserId();
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        user.setVaultGoal(goal);
        userMapper.updateById(user);
    }

    @Transactional
    public VaultTransferVO transferSurplus(String monthText) {
        Long userId = UserContext.requireCurrentUserId();
        YearMonth month = monthText == null || monthText.isBlank()
                ? YearMonth.now().minusMonths(1)
                : LedgerMath.parseMonth(monthText);
        if (!month.isBefore(YearMonth.now())) {
            throw new BusinessException(400, "只能转入已结束月份的生活费结余");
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

    public BigDecimal balanceOf(Long userId) {
        return balanceOf(selectRecords(userId));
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

    private BigDecimal goalOf(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || user.getVaultGoal() == null) {
            return LedgerMath.money(DEFAULT_GOAL);
        }
        BigDecimal goal = LedgerMath.money(user.getVaultGoal());
        return goal.signum() > 0 ? goal : LedgerMath.money(DEFAULT_GOAL);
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
