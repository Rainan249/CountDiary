package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.config.AiMemoryConfig;
import com.rainan.ledger.dto.AdminUserCreateRequest;
import com.rainan.ledger.dto.AdminUserQueryRequest;
import com.rainan.ledger.dto.AdminUserUpdateRequest;
import com.rainan.ledger.entity.BizAiConfig;
import com.rainan.ledger.entity.BizAiReport;
import com.rainan.ledger.entity.BizBudget;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.entity.BizRecurringTemplate;
import com.rainan.ledger.entity.BizVaultGoal;
import com.rainan.ledger.entity.BizVaultRecord;
import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.entity.SysUserNotice;
import com.rainan.ledger.mapper.BizAiConfigMapper;
import com.rainan.ledger.mapper.BizAiReportMapper;
import com.rainan.ledger.mapper.BizBudgetMapper;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.mapper.BizRecurringTemplateMapper;
import com.rainan.ledger.mapper.BizVaultGoalMapper;
import com.rainan.ledger.mapper.BizVaultRecordMapper;
import com.rainan.ledger.mapper.SysUserMapper;
import com.rainan.ledger.mapper.SysUserNoticeMapper;
import com.rainan.ledger.vo.AdminCategoryShareVO;
import com.rainan.ledger.vo.AdminOverviewVO;
import com.rainan.ledger.vo.AdminUserVO;
import com.rainan.ledger.vo.PageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 管理员后台：仅输出运营指标、脱敏画像与匿名聚合占比。
 * 任何方法都不得向前端返回其他用户的账单明细、备注、金额或 AI 密钥。
 */
@Service
@RequiredArgsConstructor
public class AdminService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int ROLE_USER = 0;
    private static final int ROLE_ADMIN = 1;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /**
     * 8 大核心消费分类：将内置 10 项支出分类归并为运营视角的 8 组。
     */
    private static final List<CategoryGroup> CATEGORY_GROUPS = List.of(
            new CategoryGroup("餐饮美食", "Utensils", "#FF6B6B", Set.of(1L, 2L)),
            new CategoryGroup("生活日用", "ShoppingBag", "#20C997", Set.of(5L, 10L)),
            new CategoryGroup("交通出行", "Bus", "#4DABF7", Set.of(3L)),
            new CategoryGroup("学习资料", "BookOpen", "#5C7CFA", Set.of(4L)),
            new CategoryGroup("数码娱乐", "Gamepad2", "#9775FA", Set.of(6L)),
            new CategoryGroup("服饰美妆", "Shirt", "#F06595", Set.of(7L)),
            new CategoryGroup("社交聚会", "Users", "#FCC419", Set.of(9L)),
            new CategoryGroup("医疗健康", "HeartPulse", "#FF8787", Set.of(8L)));

    private final SysUserMapper userMapper;
    private final SysUserNoticeMapper userNoticeMapper;
    private final BizCategoryMapper categoryMapper;
    private final BizRecordMapper recordMapper;
    private final BizBudgetMapper budgetMapper;
    private final BizAiConfigMapper aiConfigMapper;
    private final BizVaultRecordMapper vaultRecordMapper;
    private final BizVaultGoalMapper vaultGoalMapper;
    private final VaultService vaultService;
    private final BizRecurringTemplateMapper templateMapper;
    private final BizAiReportMapper reportMapper;
    private final PasswordEncoder passwordEncoder;
    private final AiMemoryConfig.BoundedChatMemoryRepository chatMemoryRepository;
    private final ReceiptStorageService receiptStorageService;

    public AdminOverviewVO overview() {
        List<SysUser> users = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getRole, ROLE_USER));
        long totalUsers = users.size();
        LocalDate today = LocalDate.now();
        long todayActiveUsers = users.stream()
                .map(SysUser::getLastActiveAt)
                .filter(time -> time != null && time.toLocalDate().equals(today))
                .count();

        Set<Long> aiUserIds = aiConfiguredUserIds();
        long aiAdoptedUsers = users.stream()
                .filter(user -> aiUserIds.contains(user.getId()))
                .count();

        Set<Long> regularUserIds = users.stream()
                .map(SysUser::getId)
                .collect(Collectors.toSet());
        List<BizRecord> expenseRecords = regularUserIds.isEmpty()
                ? List.of()
                : recordMapper.selectList(Wrappers.<BizRecord>lambdaQuery()
                                .eq(BizRecord::getType, 1))
                        .stream()
                        .filter(record -> regularUserIds.contains(record.getUserId()))
                        .toList();
        long totalRecords = expenseRecords.size();

        return new AdminOverviewVO(totalUsers, todayActiveUsers, totalRecords, aiAdoptedUsers,
                categoryShares(expenseRecords));
    }

    public PageVO<AdminUserVO> listUsers(AdminUserQueryRequest query) {
        int pageNo = query.getPage() == null ? 1 : query.getPage();
        int pageSize = query.getSize() == null ? 10 : query.getSize();
        if (pageNo < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new BusinessException(400, "分页参数不合法");
        }

        Set<Long> aiUserIds = aiConfiguredUserIds();
        Set<Long> usersWithGoal = goalUserIds();
        LambdaQueryWrapper<SysUser> wrapper = Wrappers.lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(nested -> nested.like(SysUser::getUsername, keyword)
                    .or()
                    .like(SysUser::getNickname, keyword));
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysUser::getStatus, query.getStatus());
        }
        if (Boolean.TRUE.equals(query.getHasAi())) {
            if (aiUserIds.isEmpty()) {
                return new PageVO<>(0L, (long) pageNo, (long) pageSize, List.of());
            }
            wrapper.in(SysUser::getId, aiUserIds);
        } else if (Boolean.FALSE.equals(query.getHasAi()) && !aiUserIds.isEmpty()) {
            wrapper.notIn(SysUser::getId, aiUserIds);
        }

        boolean ascending = "asc".equalsIgnoreCase(query.getSortOrder());
        switch (query.getSortBy() == null ? "" : query.getSortBy()) {
            case "activeDays" -> wrapper.orderBy(true, ascending, SysUser::getActiveDays);
            case "streakDays" -> wrapper.orderBy(true, ascending, SysUser::getStreakDays);
            default -> wrapper.orderBy(true, ascending, SysUser::getLastActiveAt);
        }
        wrapper.orderByDesc(SysUser::getId);

        IPage<SysUser> result = userMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        List<SysUser> users = result.getRecords();
        List<Long> userIds = users.stream().map(SysUser::getId).toList();

        Map<Long, Long> recordCounts = new HashMap<>();
        Map<Long, BigDecimal> monthSpend = new HashMap<>();
        Map<Long, BizBudget> budgets = new HashMap<>();
        if (!userIds.isEmpty()) {
            List<BizRecord> records = recordMapper.selectList(Wrappers.<BizRecord>lambdaQuery()
                    .in(BizRecord::getUserId, userIds)
                    .eq(BizRecord::getType, 1));
            String currentMonth = YearMonth.now().toString();
            for (BizRecord record : records) {
                recordCounts.merge(record.getUserId(), 1L, Long::sum);
                if (record.getRecordDate() != null
                        && YearMonth.from(record.getRecordDate()).toString().equals(currentMonth)) {
                    monthSpend.merge(record.getUserId(), LedgerMath.money(record.getAmount()), BigDecimal::add);
                }
            }
            List<BizBudget> budgetList = budgetMapper.selectList(Wrappers.<BizBudget>lambdaQuery()
                    .in(BizBudget::getUserId, userIds)
                    .eq(BizBudget::getTargetMonth, currentMonth));
            budgets = budgetList.stream()
                    .collect(Collectors.toMap(BizBudget::getUserId, Function.identity(), (left, right) -> left));
        }

        List<AdminUserVO> list = new ArrayList<>(users.size());
        for (SysUser user : users) {
            int role = normalizeRole(user.getRole());
            BigDecimal spent = monthSpend.getOrDefault(user.getId(), LedgerMath.zero());
            BizBudget budget = budgets.get(user.getId());
            String budgetStatus;
            if (budget == null || budget.getAmount() == null || budget.getAmount().signum() <= 0) {
                budgetStatus = "UNSET";
            } else if (spent.compareTo(LedgerMath.money(budget.getAmount())) > 0) {
                budgetStatus = "OVER";
            } else {
                budgetStatus = "NORMAL";
            }

            boolean isDefaultPassword = user.getPassword() != null
                    && passwordEncoder.matches("123456", user.getPassword());
            list.add(new AdminUserVO(
                    user.getId(),
                    user.getUsername(),
                    user.getNickname(),
                    role,
                    user.getStatus() == null ? 1 : user.getStatus(),
                    recordCounts.getOrDefault(user.getId(), 0L),
                    user.getActiveDays() == null ? 0 : user.getActiveDays(),
                    user.getStreakDays() == null ? 0 : user.getStreakDays(),
                    aiUserIds.contains(user.getId()),
                    usersWithGoal.contains(user.getId()),
                    budgetStatus,
                    isDefaultPassword,
                    user.getLastActiveAt(),
                    user.getCreatedAt()));
        }
        return new PageVO<>(result.getTotal(), result.getCurrent(), result.getSize(), list);
    }

    @Transactional
    public Long createUser(AdminUserCreateRequest request) {
        String username = request.getUsername().trim();
        Long existing = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .apply("LOWER(username) = LOWER({0})", username));
        if (existing > 0) {
            throw new BusinessException(400, "用户名已存在");
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setNickname(request.getNickname().trim());
        user.setRole(normalizeRole(request.getRole()));
        user.setStatus(1);
        user.setActiveDays(0);
        user.setStreakDays(0);
        user.setTokenVersion(0);
        user.setVaultGoal(new BigDecimal("1000.00"));
        try {
            userMapper.insert(user);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(400, "用户名已存在");
        }
        vaultService.ensureDefaultGoal(user.getId());
        return user.getId();
    }

    @Transactional
    public void updateUser(Long id, AdminUserUpdateRequest request) {
        requireUser(id);
        int role = normalizeRole(request.getRole());
        if (id.equals(UserContext.requireCurrentUserId()) && role != ROLE_ADMIN) {
            throw new BusinessException(400, "不能取消当前登录管理员的角色");
        }
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, id)
                .set(SysUser::getNickname, request.getNickname().trim())
                .set(SysUser::getRole, role)
                .set(SysUser::getUpdatedAt, LocalDateTime.now()));
    }

    @Transactional
    public void deleteUser(Long id) {
        SysUser user = requireUser(id);
        if (id.equals(UserContext.requireCurrentUserId())) {
            throw new BusinessException(400, "不能删除当前登录账号");
        }
        if (normalizeRole(user.getRole()) == ROLE_ADMIN) {
            Long adminCount = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                    .eq(SysUser::getRole, ROLE_ADMIN));
            if (adminCount <= 1) {
                throw new BusinessException(400, "至少需要保留一个管理员账号");
            }
        }

        List<String> receiptPaths = recordMapper.selectAllReceiptPathsByUserId(id);
        recordMapper.physicalDeleteAllByUserId(id);
        budgetMapper.delete(Wrappers.<BizBudget>lambdaQuery().eq(BizBudget::getUserId, id));
        vaultRecordMapper.delete(Wrappers.<BizVaultRecord>lambdaQuery().eq(BizVaultRecord::getUserId, id));
        vaultGoalMapper.delete(Wrappers.<BizVaultGoal>lambdaQuery().eq(BizVaultGoal::getUserId, id));
        templateMapper.delete(Wrappers.<BizRecurringTemplate>lambdaQuery()
                .eq(BizRecurringTemplate::getUserId, id));
        categoryMapper.delete(Wrappers.<BizCategory>lambdaQuery().eq(BizCategory::getUserId, id));
        userNoticeMapper.delete(Wrappers.<SysUserNotice>lambdaQuery().eq(SysUserNotice::getUserId, id));
        aiConfigMapper.delete(Wrappers.<BizAiConfig>lambdaQuery().eq(BizAiConfig::getUserId, id));
        reportMapper.delete(Wrappers.<BizAiReport>lambdaQuery().eq(BizAiReport::getUserId, id));
        userMapper.deleteById(id);
        chatMemoryRepository.evictByUserId(id);
        receiptPaths.stream().distinct().forEach(receiptStorageService::deleteIfExists);
    }

    public void updateStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(400, "账号状态仅支持 0 或 1");
        }
        requireUser(id);
        if (id.equals(UserContext.requireCurrentUserId()) && status == 0) {
            throw new BusinessException(400, "不能禁用当前登录账号");
        }
        var update = Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, id)
                .set(SysUser::getStatus, status)
                .set(SysUser::getUpdatedAt, LocalDateTime.now());
        if (status == 0) {
            update.setSql("token_version = COALESCE(token_version, 0) + 1");
        }
        userMapper.update(null, update);
    }

    public void resetPassword(Long id) {
        requireUser(id);
        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, id)
                .set(SysUser::getPassword, passwordEncoder.encode("123456"))
                .setSql("token_version = COALESCE(token_version, 0) + 1")
                .set(SysUser::getUpdatedAt, LocalDateTime.now()));
    }

    private List<AdminCategoryShareVO> categoryShares(List<BizRecord> records) {
        BigDecimal[] amounts = new BigDecimal[CATEGORY_GROUPS.size()];
        long[] counts = new long[CATEGORY_GROUPS.size()];
        for (int index = 0; index < amounts.length; index++) {
            amounts[index] = LedgerMath.zero();
        }

        BigDecimal total = LedgerMath.zero();
        for (BizRecord record : records) {
            int index = groupIndexOf(record.getCategoryId());
            if (index < 0) {
                continue;
            }
            BigDecimal amount = LedgerMath.money(record.getAmount());
            amounts[index] = amounts[index].add(amount);
            counts[index] += 1;
            total = total.add(amount);
        }

        List<AdminCategoryShareVO> shares = new ArrayList<>(CATEGORY_GROUPS.size());
        for (int index = 0; index < CATEGORY_GROUPS.size(); index++) {
            CategoryGroup group = CATEGORY_GROUPS.get(index);
            double percentage = total.signum() == 0
                    ? 0.0
                    : amounts[index].multiply(HUNDRED)
                            .divide(total, 1, RoundingMode.HALF_UP)
                            .doubleValue();
            shares.add(new AdminCategoryShareVO(group.name(), group.icon(), group.color(),
                    percentage, counts[index]));
        }
        return shares;
    }

    private Set<Long> aiConfiguredUserIds() {
        return aiConfigMapper.selectList(Wrappers.<BizAiConfig>lambdaQuery()
                        .and(w -> w.eq(BizAiConfig::getUseDefault, 1)
                                .or(x -> x.isNotNull(BizAiConfig::getApiKey)
                                        .ne(BizAiConfig::getApiKey, ""))))
                .stream()
                .filter(config -> Integer.valueOf(1).equals(config.getUseDefault())
                        || StringUtils.hasText(config.getApiKey()))
                .map(BizAiConfig::getUserId)
                .collect(Collectors.toCollection(HashSet::new));
    }

    private int groupIndexOf(Long categoryId) {
        if (categoryId == null) {
            return -1;
        }
        for (int index = 0; index < CATEGORY_GROUPS.size(); index++) {
            if (CATEGORY_GROUPS.get(index).categoryIds().contains(categoryId)) {
                return index;
            }
        }
        return -1;
    }

    private Set<Long> goalUserIds() {
        return vaultGoalMapper.selectList(Wrappers.<BizVaultGoal>lambdaQuery()
                        .select(BizVaultGoal::getUserId))
                .stream()
                .map(BizVaultGoal::getUserId)
                .collect(Collectors.toSet());
    }

    private SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(400, "用户不存在");
        }
        return user;
    }

    private int normalizeRole(Integer role) {
        return role != null && role == ROLE_ADMIN ? ROLE_ADMIN : ROLE_USER;
    }

    private record CategoryGroup(String name, String icon, String color, Set<Long> categoryIds) {
    }
}
