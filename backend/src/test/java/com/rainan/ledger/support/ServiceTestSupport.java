package com.rainan.ledger.support;

import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.JwtUtil;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.BudgetSaveRequest;
import com.rainan.ledger.dto.LoginRequest;
import com.rainan.ledger.dto.RecordSaveRequest;
import com.rainan.ledger.dto.RegisterRequest;
import com.rainan.ledger.dto.VaultRecordSaveRequest;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.mapper.BizBudgetMapper;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.mapper.BizVaultGoalMapper;
import com.rainan.ledger.mapper.BizVaultRecordMapper;
import com.rainan.ledger.mapper.SysUserMapper;
import com.rainan.ledger.service.AnalyticsService;
import com.rainan.ledger.service.AuthService;
import com.rainan.ledger.service.BudgetService;
import com.rainan.ledger.service.RecordService;
import com.rainan.ledger.service.VaultService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 服务层测试基座：完整 Spring 上下文 + 独立临时 SQLite 库，每个测试方法结束时事务回滚。
 * 所有业务方法依赖 UserContext，测试通过 {@link #newUser()} / {@link #loginAs(Long)} 切换当前用户。
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public abstract class ServiceTestSupport {

    protected static final String DEFAULT_PASSWORD = "Passw0rd!";

    @Autowired
    protected AuthService authService;
    @Autowired
    protected RecordService recordService;
    @Autowired
    protected VaultService vaultService;
    @Autowired
    protected BudgetService budgetService;
    @Autowired
    protected AnalyticsService analyticsService;
    @Autowired
    protected JwtUtil jwtUtil;

    @Autowired
    protected SysUserMapper userMapper;
    @Autowired
    protected BizRecordMapper recordMapper;
    @Autowired
    protected BizBudgetMapper budgetMapper;
    @Autowired
    protected BizVaultGoalMapper goalMapper;
    @Autowired
    protected BizVaultRecordMapper vaultMapper;

    @AfterEach
    void clearUserContext() {
        UserContext.clear();
    }

    /**
     * 注册一个随机用户名的普通用户，并把当前上下文切换到该用户。
     */
    protected Long newUser() {
        return registerUser(randomUsername());
    }

    protected String randomUsername() {
        return "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    protected RegisterRequest registerRequest(String username) {
        RegisterRequest request = new RegisterRequest();
        request.setUsername(username);
        request.setPassword(DEFAULT_PASSWORD);
        request.setNickname("测试用户");
        return request;
    }

    protected LoginRequest loginRequest(String username) {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword(DEFAULT_PASSWORD);
        return request;
    }

    protected Long registerUser(String username) {
        Long userId = authService.register(registerRequest(username)).getUserId();
        UserContext.setCurrentUser(userId, 0);
        return userId;
    }

    protected void loginAs(Long userId) {
        UserContext.setCurrentUser(userId, 0);
    }

    protected BusinessException expectError(int code, Executable executable) {
        BusinessException error = assertThrows(BusinessException.class, executable);
        assertEquals(code, error.getCode(), "业务异常码不符：" + error.getMessage());
        return error;
    }

    protected RecordSaveRequest recordRequest(long categoryId, String amount, LocalDate date, String remark) {
        RecordSaveRequest request = new RecordSaveRequest();
        request.setCategoryId(categoryId);
        request.setAmount(new BigDecimal(amount));
        request.setRecordDate(date);
        request.setRemark(remark);
        return request;
    }

    /**
     * 直接写库插入一笔支出流水，用于绕过校验构造统计场景。
     */
    protected Long insertExpense(Long userId, long categoryId, String amount, LocalDate date, String remark) {
        BizRecord record = new BizRecord();
        record.setUserId(userId);
        record.setCategoryId(categoryId);
        record.setType(1);
        record.setAmount(new BigDecimal(amount));
        record.setRecordDate(date);
        record.setRemark(remark == null ? "" : remark);
        record.setSource(0);
        recordMapper.insert(record);
        return record.getId();
    }

    protected Long ensureGoal(Long userId) {
        return vaultService.ensureDefaultGoal(userId).getId();
    }

    protected VaultRecordSaveRequest vaultRequest(Long goalId, int type, String sourceTag, String amount,
                                                  LocalDate date) {
        VaultRecordSaveRequest request = new VaultRecordSaveRequest();
        request.setGoalId(goalId);
        request.setType(type);
        request.setSourceTag(sourceTag);
        request.setAmount(new BigDecimal(amount));
        request.setRecordDate(date);
        request.setRemark("");
        return request;
    }

    protected Long deposit(Long goalId, String amount) {
        return vaultService.create(vaultRequest(goalId, 1, "兼职奖学金", amount, LocalDate.now()));
    }

    protected Long withdraw(Long goalId, String amount) {
        return vaultService.create(vaultRequest(goalId, 2, "心愿支取", amount, LocalDate.now()));
    }

    protected void saveBudget(YearMonth month, String amount) {
        BudgetSaveRequest request = new BudgetSaveRequest();
        request.setTargetMonth(month.toString());
        request.setAmount(new BigDecimal(amount));
        budgetService.save(request);
    }

    protected static void assertAmount(String expected, BigDecimal actual) {
        assertNotNull(actual, "金额不应为空");
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "金额应为 " + expected + "，实际为 " + actual);
    }

    protected static void assertMoney(String expected, BigDecimal actual) {
        assertAmount(expected, actual);
        assertEquals(2, actual.scale(), "金额应保留两位小数，实际为 " + actual);
    }
}
