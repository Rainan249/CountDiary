package com.rainan.ledger.service;

import com.rainan.ledger.common.AiUrlUtils;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.config.AiMemoryConfig;
import com.rainan.ledger.dto.AdminDefaultAiConfigSaveRequest;
import com.rainan.ledger.dto.AiConfigSaveRequest;
import com.rainan.ledger.dto.RecordQueryRequest;
import com.rainan.ledger.entity.BizAiConfig;
import com.rainan.ledger.entity.SysAiDefaultConfig;
import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.mapper.BizAiConfigMapper;
import com.rainan.ledger.mapper.SysAiDefaultConfigMapper;
import com.rainan.ledger.support.ServiceTestSupport;
import com.rainan.ledger.vo.AdminDefaultAiConfigVO;
import com.rainan.ledger.vo.AiConfigVO;
import com.rainan.ledger.vo.BudgetVO;
import com.rainan.ledger.vo.RecordExportRow;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityAndRegressionTest extends ServiceTestSupport {

    @Autowired
    private AdminService adminService;
    @Autowired
    private AiConfigService aiConfigService;
    @Autowired
    private BizAiConfigMapper aiConfigMapper;
    @Autowired
    private SysAiDefaultConfigMapper aiDefaultConfigMapper;

    @Test
    @DisplayName("删除小金库存入记录若会导致负余额则拒绝")
    void deleteVaultDepositPreventingNegativeBalance() {
        Long userId = newUser();
        Long goalId = ensureGoal(userId);
        Long depositId = deposit(goalId, "100.00");
        withdraw(goalId, "80.00");

        expectError(400, () -> vaultService.delete(depositId));
        assertMoney("20.00", vaultService.balanceOf(userId, goalId));
    }

    @Test
    @DisplayName("微超支预算按实际金额判定为 EXCEEDED 而非受四舍五入影响")
    void budgetMicroOverageIsExceeded() {
        Long userId = newUser();
        YearMonth month = YearMonth.now();
        saveBudget(month, "10000.00");
        insertExpense(userId, 1L, "10000.01", month.atDay(1), "大额支出");

        BudgetVO overview = budgetService.getOverview(month.toString());
        assertEquals("EXCEEDED", overview.getAlertLevel());
    }

    @Test
    @DisplayName("管理员重置密码会递增 token_version 使旧 token 失效")
    void adminResetPasswordIncrementsTokenVersion() {
        Long userId = newUser();
        SysUser before = userMapper.selectById(userId);
        int oldVersion = before.getTokenVersion() == null ? 0 : before.getTokenVersion();

        UserContext.setCurrentUser(1L, 1);
        adminService.resetPassword(userId);

        SysUser after = userMapper.selectById(userId);
        assertEquals(oldVersion + 1, after.getTokenVersion());
    }

    @Test
    @DisplayName("AiUrlUtils 拦截内网与元数据地址并正确校验同源")
    void aiUrlUtilsBlocksPrivateIpsAndChecksOrigin() {
        expectError(400, () -> AiUrlUtils.validateExternalUrl("http://127.0.0.1:8080/v1", false));
        expectError(400, () -> AiUrlUtils.validateExternalUrl("http://169.254.169.254/latest/meta-data", false));
        expectError(400, () -> AiUrlUtils.validateExternalUrl("http://10.0.0.1/v1", false));
        expectError(400, () -> AiUrlUtils.validateExternalUrl("file:///etc/passwd", false));

        assertTrue(AiUrlUtils.sameOrigin("https://api.deepseek.com/v1", "https://API.DEEPSEEK.COM:443/v2"));
        assertFalse(AiUrlUtils.sameOrigin("https://api.deepseek.com/v1", "https://evil.example.com/v1"));
    }

    @Test
    @DisplayName("AI API Key 加密落库且切换 baseUrl 时禁止复用脱敏占位符")
    void aiConfigEncryptsKeyAndBlocksCrossOriginMaskReuse() {
        Long userId = newUser();

        BizAiConfig existing = new BizAiConfig();
        existing.setUserId(userId);
        existing.setBaseUrl("https://api.deepseek.com/v1");
        existing.setApiKey("sk-live-secret-1234567890");
        existing.setModelName("deepseek-chat");
        aiConfigMapper.insert(existing);

        // 透明兼容明文历史记录
        assertEquals("sk-live-secret-1234567890", aiConfigService.decryptApiKey(existing.getApiKey()));
        assertEquals("sk-****7890", aiConfigService.getConfig().getApiKey());

        // 更改不同源 baseUrl 同时提交 **** 应被拒绝（无需触发真实外部 DNS）
        AiConfigSaveRequest hijack = new AiConfigSaveRequest();
        hijack.setBaseUrl("https://1.1.1.1/v1");
        hijack.setApiKey("sk-****7890");
        hijack.setModelName("deepseek-chat");
        expectError(400, () -> aiConfigService.save(hijack));

        // 同源保存真实 Key 会加密落库
        AiConfigSaveRequest valid = new AiConfigSaveRequest();
        valid.setBaseUrl("https://1.1.1.1/v1");
        valid.setApiKey("sk-new-secret-abcdef1234");
        valid.setModelName("deepseek-chat");
        aiConfigService.save(valid);

        BizAiConfig saved = aiConfigMapper.selectOne(
                Wrappers.<BizAiConfig>lambdaQuery().eq(BizAiConfig::getUserId, userId));
        assertNotNull(saved);
        assertTrue(saved.getApiKey().startsWith("enc:v1:"));
        assertEquals("sk-new-secret-abcdef1234", aiConfigService.decryptApiKey(saved.getApiKey()));
    }

    @Test
    @DisplayName("管理员默认 AI 需用户主动选用，支持个人覆盖与一键清除且不泄露敏感信息")
    void adminDefaultAiConfigFallbackAndIsolation() {
        Long userId = newUser();

        AdminDefaultAiConfigSaveRequest saveReq = new AdminDefaultAiConfigSaveRequest();
        saveReq.setEnabled(true);
        saveReq.setBaseUrl("https://1.1.1.1/v1");
        saveReq.setApiKey("cgy1234567890");
        saveReq.setModelName("gpt-4o-mini");
        aiConfigService.saveAdminDefaultConfig(saveReq);

        SysAiDefaultConfig raw = aiDefaultConfigMapper.selectById(SysAiDefaultConfig.SINGLETON_ID);
        assertNotNull(raw);
        assertTrue(raw.getApiKey().startsWith("enc:v1:"));

        AdminDefaultAiConfigVO adminView = aiConfigService.getAdminDefaultConfig();
        assertTrue(adminView.getEnabled());
        assertTrue(adminView.getHasApiKey());
        assertEquals("https://1.1.1.1/v1", adminView.getBaseUrl());
        assertEquals("cgy****7890", adminView.getApiKey());
        assertEquals("gpt-4o-mini", adminView.getModelName());

        // 管理员开启默认 AI 后，未主动选用的普通用户仍处于未配置状态（不自动生效）
        UserContext.setCurrentUser(userId, 0);
        AiConfigVO initialView = aiConfigService.getConfig();
        assertFalse(initialView.getHasApiKey());
        assertFalse(initialView.getUsingDefault());
        assertTrue(initialView.getDefaultAvailable());
        assertEquals("", initialView.getDefaultModelName());
        expectError(400, () -> aiConfigService.resolveEffectiveConfig(userId));

        // 用户主动选用默认配置：生效但不下发管理员 baseUrl、apiKey 与真实模型型号
        aiConfigService.useDefaultConfig();
        AiConfigVO optedInView = aiConfigService.getConfig();
        assertTrue(optedInView.getHasApiKey());
        assertTrue(optedInView.getUsingDefault());
        assertEquals("", optedInView.getBaseUrl());
        assertEquals("", optedInView.getApiKey());
        assertEquals(AiConfigService.SYSTEM_DEFAULT_MODEL_LABEL, optedInView.getModelName());

        AiConfigService.EffectiveAiConfig effective = aiConfigService.resolveEffectiveConfig(userId);
        assertEquals("https://1.1.1.1/v1", effective.baseUrl());
        assertEquals("cgy1234567890", effective.plainApiKey());
        assertEquals("gpt-4o-mini", effective.modelName());

        // 用户保存个人配置后优先使用个人配置
        AiConfigSaveRequest custom = new AiConfigSaveRequest();
        custom.setBaseUrl("https://1.1.1.1/v1");
        custom.setApiKey("sk-personal-9999");
        custom.setModelName("custom-model");
        aiConfigService.save(custom);

        AiConfigVO customView = aiConfigService.getConfig();
        assertFalse(customView.getUsingDefault());
        assertEquals("custom-model", aiConfigService.resolveEffectiveConfig(userId).modelName());

        // 用户点击清除配置后回到未配置状态（既不用个人也不用默认）
        aiConfigService.deleteUserConfig();
        AiConfigVO clearedView = aiConfigService.getConfig();
        assertFalse(clearedView.getHasApiKey());
        assertFalse(clearedView.getUsingDefault());
        assertTrue(clearedView.getDefaultAvailable());
        expectError(400, () -> aiConfigService.resolveEffectiveConfig(userId));

        // 管理员关闭全站默认后，已选用的用户也不能继续调用
        aiConfigService.useDefaultConfig();
        AdminDefaultAiConfigSaveRequest disableReq = new AdminDefaultAiConfigSaveRequest();
        disableReq.setEnabled(false);
        disableReq.setBaseUrl("https://1.1.1.1/v1");
        disableReq.setApiKey("cgy****7890");
        disableReq.setModelName("gpt-4o-mini");
        aiConfigService.saveAdminDefaultConfig(disableReq);

        assertFalse(aiConfigService.getConfig().getHasApiKey());
        assertFalse(aiConfigService.getConfig().getDefaultAvailable());
        expectError(400, () -> aiConfigService.resolveEffectiveConfig(userId));
    }

    @Test
    @DisplayName("有界 ChatMemory 遵守容量上限且按用户清理")
    void boundedChatMemoryEvictsByLruAndUser() {
        AiMemoryConfig.BoundedChatMemoryRepository repo =
                new AiMemoryConfig.BoundedChatMemoryRepository(2, Duration.ofHours(1));
        repo.saveAll("1:c1", List.of(new UserMessage("hi 1")));
        repo.saveAll("2:c2", List.of(new UserMessage("hi 2")));
        repo.saveAll("1:c3", List.of(new UserMessage("hi 3")));

        assertEquals(2, repo.findConversationIds().size());
        assertTrue(repo.findByConversationId("1:c1").isEmpty());

        repo.evictByUserId(1L);
        assertTrue(repo.findByConversationId("1:c3").isEmpty());
        assertEquals(1, repo.findByConversationId("2:c2").size());
    }

    @Test
    @DisplayName("Excel 导出对公式前缀备注进行转义")
    void excelExportSanitizesFormulaInjection() {
        Long userId = newUser();
        insertExpense(userId, 1L, "12.00", LocalDate.now(), "=HYPERLINK(\"http://evil\")");

        List<RecordExportRow> rows = recordService.listForExport(new RecordQueryRequest());
        assertEquals(1, rows.size());
        assertEquals("'=HYPERLINK(\"http://evil\")", rows.get(0).getRemark());
    }

    @Test
    @DisplayName("月份解析严格校验 4 位年份")
    void parseMonthRejectsNonFourDigitYear() {
        assertThrows(BusinessException.class, () -> LedgerMath.parseMonth("+10000-01"));
        assertThrows(BusinessException.class, () -> LedgerMath.parseMonth("2026-13"));
        assertEquals(YearMonth.of(2026, 12), LedgerMath.parseMonth("2026-12"));
    }
}
