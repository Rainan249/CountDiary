package com.rainan.ledger.service;

import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.CategorySaveRequest;
import com.rainan.ledger.dto.TemplateSaveRequest;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.support.ServiceTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForeignKeyEnforcementTest extends ServiceTestSupport {

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private CategoryService categoryService;
    @Autowired
    private RecurringTemplateService templateService;
    @Autowired
    private UserNoticeService userNoticeService;
    @Autowired
    private AdminService adminService;

    @Test
    @DisplayName("SQLite 测试连接默认开启 PRAGMA foreign_keys = 1")
    void sqliteForeignKeysPragmaIsEnabled() {
        Integer enabled = jdbcTemplate.queryForObject("PRAGMA foreign_keys", Integer.class);
        assertEquals(1, enabled, "当前 SQLite 连接必须开启外键强约束");
    }

    @Test
    @DisplayName("向 biz_record 插入不存在的 user_id 或 category_id 触发数据库外键约束异常")
    void insertRecordWithInvalidForeignKeysThrowsDataIntegrityViolation() {
        Long validUserId = newUser();

        BizRecord badUserRecord = new BizRecord();
        badUserRecord.setUserId(999_999_999L);
        badUserRecord.setCategoryId(1L);
        badUserRecord.setType(1);
        badUserRecord.setAmount(new BigDecimal("12.00"));
        badUserRecord.setRecordDate(LocalDate.now());
        badUserRecord.setRemark("非法用户外键");
        badUserRecord.setSource(0);
        badUserRecord.setDeleted(0);
        assertThrows(DataIntegrityViolationException.class, () -> recordMapper.insert(badUserRecord));

        BizRecord badCategoryRecord = new BizRecord();
        badCategoryRecord.setUserId(validUserId);
        badCategoryRecord.setCategoryId(999_999_999L);
        badCategoryRecord.setType(1);
        badCategoryRecord.setAmount(new BigDecimal("12.00"));
        badCategoryRecord.setRecordDate(LocalDate.now());
        badCategoryRecord.setRemark("非法分类外键");
        badCategoryRecord.setSource(0);
        badCategoryRecord.setDeleted(0);
        assertThrows(DataIntegrityViolationException.class, () -> recordMapper.insert(badCategoryRecord));
    }

    @Test
    @DisplayName("开启外键约束下 AdminService.deleteUser 可干净删除含全量关联数据的用户且无外键违例")
    void adminDeleteUserSucceedsUnderForeignKeyEnforcement() {
        Long studentId = newUser();

        // 1) 自定义分类
        CategorySaveRequest catReq = new CategorySaveRequest();
        catReq.setName("外键测试分类");
        catReq.setType(1);
        catReq.setIcon("ShoppingBag");
        catReq.setColor("#356891");
        catReq.setSortOrder(50);
        Long customCatId = categoryService.createCustom(catReq);

        // 2) 正常账单 + 回收站软删账单（均引用自定义分类）
        recordService.create(recordRequest(customCatId, "25.00", LocalDate.now(), "正常账单"));
        Long trashedId = recordService.create(recordRequest(customCatId, "18.00", LocalDate.now(), "回收站账单"));
        recordService.delete(trashedId);

        // 3) 固定支出模板（引用自定义分类）
        TemplateSaveRequest tplReq = new TemplateSaveRequest();
        tplReq.setCategoryId(customCatId);
        tplReq.setTitle("月度订阅");
        tplReq.setAmount(new BigDecimal("19.90"));
        tplReq.setBillingDay(1);
        tplReq.setAutoGenerate(1);
        templateService.create(tplReq);

        // 4) 月度预算 + 小金库目标与流水
        saveBudget(YearMonth.now(), "1500.00");
        Long goalId = ensureGoal(studentId);
        deposit(goalId, "200.00");

        // 5) 管理员发送定向通知并删除该用户
        UserContext.setCurrentUser(1L, 1);
        userNoticeService.sendNotice(studentId, "账号清理前通知");

        adminService.deleteUser(studentId);

        assertNull(userMapper.selectById(studentId));
        List<Map<String, Object>> violations = jdbcTemplate.queryForList("PRAGMA foreign_key_check");
        assertTrue(violations.isEmpty(), "删号后不应存在任何外键违例：" + violations);
    }
}
