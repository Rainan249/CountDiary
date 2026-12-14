package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.CategorySaveRequest;
import com.rainan.ledger.dto.TemplateSaveRequest;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.SysUserNotice;
import com.rainan.ledger.mapper.BizCategoryMapper;
import com.rainan.ledger.mapper.SysUserNoticeMapper;
import com.rainan.ledger.support.ServiceTestSupport;
import com.rainan.ledger.vo.CategoryVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CategoryServiceTest extends ServiceTestSupport {

    @Autowired
    private CategoryService categoryService;
    @Autowired
    private RecurringTemplateService templateService;
    @Autowired
    private AdminService adminService;
    @Autowired
    private UserNoticeService userNoticeService;
    @Autowired
    private BizCategoryMapper categoryMapper;
    @Autowired
    private SysUserNoticeMapper userNoticeMapper;

    private CategorySaveRequest categoryReq(String name, int type, String icon, String color, Integer sortOrder) {
        CategorySaveRequest req = new CategorySaveRequest();
        req.setName(name);
        req.setType(type);
        req.setIcon(icon);
        req.setColor(color);
        req.setSortOrder(sortOrder);
        return req;
    }

    @Test
    @DisplayName("用户自定义分类 CRUD、重名与格式校验以及跨用户越权防护（403）")
    void customCategoryCrudAndCrossUserForbidden() {
        Long userA = newUser();

        // 默认可见 10 项内置支出分类（isSystem = 1, custom = false）
        List<CategoryVO> initial = categoryService.list(1);
        assertEquals(10, initial.size());
        assertTrue(initial.stream().allMatch(c -> Integer.valueOf(1).equals(c.getIsSystem()) && !Boolean.TRUE.equals(c.getCustom())));

        // 重名（与内置分类同名）和非法颜色/图标被拒绝
        expectError(400, () -> categoryService.createCustom(categoryReq("餐饮美食", 1, "Utensils", "#356891", 11)));
        expectError(400, () -> categoryService.createCustom(categoryReq("宠物开销", 1, "bad icon!", "#356891", 11)));
        expectError(400, () -> categoryService.createCustom(categoryReq("宠物开销", 1, "HeartPulse", "red", 11)));

        // 新增与修改本人自定义分类
        Long catId = categoryService.createCustom(categoryReq("宠物开销", 1, "HeartPulse", "#d47a55", 20));
        assertNotNull(catId);
        List<CategoryVO> afterCreate = categoryService.list(1);
        assertEquals(11, afterCreate.size());
        CategoryVO created = afterCreate.stream().filter(c -> c.getId().equals(catId)).findFirst().orElseThrow();
        assertTrue(Boolean.TRUE.equals(created.getCustom()));
        assertEquals(0, created.getIsSystem());
        assertEquals("#D47A55", created.getColor());

        categoryService.updateCustom(catId, categoryReq("毛孩子基金", 1, "ShoppingBag", "#356891", 25));
        assertEquals("毛孩子基金", categoryMapper.selectById(catId).getName());

        // 本人不可修改或删除系统分类 -> 403
        expectError(403, () -> categoryService.updateCustom(1L, categoryReq("改系统分类", 1, "Utensils", "#356891", 1)));
        expectError(403, () -> categoryService.deleteCustom(1L));

        // 切换到用户 B：列表不可见用户 A 的自定义分类，且修改/删除/记账/建模板均 403
        newUser();
        assertFalse(categoryService.list(1).stream().anyMatch(c -> c.getId().equals(catId)));
        expectError(403, () -> categoryService.updateCustom(catId, categoryReq("偷改", 1, "Bus", "#356891", 1)));
        expectError(403, () -> categoryService.deleteCustom(catId));
        expectError(403, () -> recordService.create(recordRequest(catId, "18.00", LocalDate.now(), "越权记账")));

        TemplateSaveRequest tplReq = new TemplateSaveRequest();
        tplReq.setCategoryId(catId);
        tplReq.setTitle("越权模板");
        tplReq.setAmount(new BigDecimal("30.00"));
        tplReq.setBillingDay(1);
        tplReq.setAutoGenerate(1);
        expectError(403, () -> templateService.create(tplReq));

        // 切回用户 A：可以使用自己创建的分类记账
        loginAs(userA);
        Long recId = recordService.create(recordRequest(catId, "45.00", LocalDate.now(), "买猫粮"));
        assertNotNull(recId);
    }

    @Test
    @DisplayName("分类被正常账单、回收站账单或固定支出模板引用时禁止删除，彻底清理引用后允许删除")
    void deleteCategoryBlockedByActiveOrTrashedRecordsAndTemplates() {
        newUser();

        // 1) 账单 + 回收站引用拦截
        Long catId = categoryService.createCustom(categoryReq("摄影器材", 1, "Gamepad2", "#356891", 30));
        Long recordId = recordService.create(recordRequest(catId, "199.00", LocalDate.now(), "三脚架"));

        // 正常账单引用 -> 禁止删除
        expectError(400, () -> categoryService.deleteCustom(catId));

        // 移入回收站后（deleted = 1）-> 仍必须禁止删除！
        recordService.delete(recordId);
        expectError(400, () -> categoryService.deleteCustom(catId));

        // 从回收站彻底删除账单后 -> 引用清零，允许删除分类
        recordService.permanentDelete(recordId);
        categoryService.deleteCustom(catId);
        assertNull(categoryMapper.selectById(catId));

        // 2) 固定支出模板引用拦截
        Long tplCatId = categoryService.createCustom(categoryReq("云盘会员", 1, "ShoppingBag", "#588C79", 31));
        TemplateSaveRequest tplReq = new TemplateSaveRequest();
        tplReq.setCategoryId(tplCatId);
        tplReq.setTitle("网盘月费");
        tplReq.setAmount(new BigDecimal("18.00"));
        tplReq.setBillingDay(10);
        tplReq.setAutoGenerate(1);
        Long templateId = templateService.create(tplReq);

        expectError(400, () -> categoryService.deleteCustom(tplCatId));
        templateService.delete(templateId);
        categoryService.deleteCustom(tplCatId);
        assertNull(categoryMapper.selectById(tplCatId));
    }

    @Test
    @DisplayName("管理员系统分类 CRUD、保护内置 13 项不被删除，以及删用户连带清理自定义分类与通知")
    void adminSystemCategoryManagementAndDeleteUserCleanup() {
        Long studentId = newUser();
        Long studentCustomCatId = categoryService.createCustom(categoryReq("社团经费", 1, "Users", "#9B6B83", 40));

        // 切换到管理员
        UserContext.setCurrentUser(1L, 1);

        // 1) 系统分类列表仅含 user_id IS NULL，不包含学生私有分类
        List<CategoryVO> sysAll = categoryService.listSystem(null);
        assertTrue(sysAll.size() >= 13);
        assertFalse(sysAll.stream().anyMatch(c -> c.getId().equals(studentCustomCatId)));

        // 2) 核心内置分类（id <= 13, is_system = 1）禁止删除与修改 type，允许编辑名称/颜色/排序
        expectError(400, () -> categoryService.deleteSystem(1L));
        expectError(400, () -> categoryService.updateSystem(1L, categoryReq("餐饮美食", 2, "Utensils", "#FF6B6B", 1)));
        categoryService.updateSystem(1L, categoryReq("餐饮美食", 1, "Utensils", "#E06666", 1));
        assertEquals("#E06666", categoryMapper.selectById(1L).getColor());

        // 3) 管理员新增扩展系统分类，被回收站账单引用时禁止删除，清理后可删除
        Long sysExtId = categoryService.createSystem(categoryReq("校园健身", 1, "HeartPulse", "#588C79", 11));
        loginAs(studentId);
        assertTrue(categoryService.list(1).stream().anyMatch(c -> c.getId().equals(sysExtId)));
        Long recId = recordService.create(recordRequest(sysExtId, "35.00", LocalDate.now(), "健身房次卡"));
        recordService.delete(recId);

        UserContext.setCurrentUser(1L, 1);
        expectError(400, () -> categoryService.deleteSystem(sysExtId));

        loginAs(studentId);
        recordService.permanentDelete(recId);

        UserContext.setCurrentUser(1L, 1);
        categoryService.deleteSystem(sysExtId);
        assertNull(categoryMapper.selectById(sysExtId));

        // 4) 发送定向通知后删除用户，校验自定义分类与通知均被清理
        userNoticeService.sendNotice(studentId, "测试清理通知");
        assertTrue(userNoticeMapper.selectCount(
                Wrappers.<SysUserNotice>lambdaQuery().eq(SysUserNotice::getUserId, studentId)) > 0);

        adminService.deleteUser(studentId);
        assertEquals(0L, categoryMapper.selectCount(
                Wrappers.<BizCategory>lambdaQuery().eq(BizCategory::getUserId, studentId)));
        assertEquals(0L, userNoticeMapper.selectCount(
                Wrappers.<SysUserNotice>lambdaQuery().eq(SysUserNotice::getUserId, studentId)));
    }

    @Test
    @DisplayName("固定支出手动确认入账同步更新 lastGeneratedMonth，且当月仍可继续手工补录")
    void triggerRecurringTemplateAdvancesLastGeneratedMonthWithoutBlockingBackfill() {
        newUser();
        TemplateSaveRequest req = new TemplateSaveRequest();
        req.setCategoryId(5L);
        req.setTitle("校园网宽带");
        req.setAmount(new BigDecimal("50.00"));
        req.setBillingDay(1);
        req.setAutoGenerate(1);
        req.setRemark("宿舍月租");

        Long tplId = templateService.create(req);
        assertNull(templateService.list().get(0).getLastGeneratedMonth());

        // 首次触发本月入账：同步写入 lastGeneratedMonth
        LocalDate today = LocalDate.now();
        Long firstRecordId = templateService.trigger(tplId, today);
        assertNotNull(firstRecordId);
        String thisMonth = java.time.YearMonth.from(today).toString();
        assertEquals(thisMonth, templateService.list().get(0).getLastGeneratedMonth());

        // 历史月份补录不回退 lastGeneratedMonth，同月再次手动补录不被阻塞
        Long backfillRecordId = templateService.trigger(tplId, today.minusMonths(1));
        Long secondRecordId = templateService.trigger(tplId, today);
        assertNotNull(backfillRecordId);
        assertNotNull(secondRecordId);
        assertEquals(thisMonth, templateService.list().get(0).getLastGeneratedMonth());
    }
}
