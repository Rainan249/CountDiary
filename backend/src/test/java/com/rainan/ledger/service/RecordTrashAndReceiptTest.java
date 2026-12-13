package com.rainan.ledger.service;

import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.RecordQueryRequest;
import com.rainan.ledger.dto.RecordSaveRequest;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.support.ServiceTestSupport;
import com.rainan.ledger.vo.AdminOverviewVO;
import com.rainan.ledger.vo.BudgetVO;
import com.rainan.ledger.vo.MonthlyOverviewVO;
import com.rainan.ledger.vo.PageVO;
import com.rainan.ledger.vo.ReceiptUploadVO;
import com.rainan.ledger.vo.RecordExportRow;
import com.rainan.ledger.vo.RecordVO;
import com.rainan.ledger.vo.UserAchievementVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecordTrashAndReceiptTest extends ServiceTestSupport {

    private static final byte[] VALID_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };
    private static final byte[] VALID_JPEG = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46
    };
    private static final byte[] VALID_WEBP = new byte[]{
            'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00,
            'W', 'E', 'B', 'P', 'V', 'P', '8', ' '
    };

    @Autowired
    private AchievementService achievementService;
    @Autowired
    private AdminService adminService;

    @Test
    @DisplayName("软删除后统计、预算、导出、成就、小金库结余与后台概览均不再计入，恢复后重新计入")
    void softDeleteExcludesFromAllQueriesAndRestoreReincludes() {
        Long userId = newUser();
        YearMonth currentMonth = YearMonth.now();
        YearMonth prevMonth = currentMonth.minusMonths(1);

        saveBudget(currentMonth, "500.00");
        saveBudget(prevMonth, "400.00");

        Long keepId = recordService.create(recordRequest(1L, "80.00", currentMonth.atDay(1), "保留支出"));
        Long trashId = recordService.create(recordRequest(2L, "120.00", currentMonth.atDay(2), "待软删支出"));
        Long prevId = recordService.create(recordRequest(1L, "100.00", prevMonth.atDay(5), "上月支出"));

        // 软删前基线校验
        assertAmount("200.00", budgetService.getOverview(currentMonth.toString()).getUsedAmount());
        assertAmount("200.00", analyticsService.overview(currentMonth.toString()).getTotalExpense());
        assertEquals(3L, achievementService.getUserAchievements().getTotalRecords());
        assertAmount("300.00", vaultService.summary().getLastMonthSurplus());

        UserContext.setCurrentUser(1L, 1);
        long adminRecordsBefore = adminService.overview().getTotalRecords();
        loginAs(userId);

        // 执行软删除（本月 120 与上月 100）
        recordService.delete(trashId);
        recordService.delete(prevId);

        // 1) 普通分页与导出不再包含
        PageVO<RecordVO> activePage = recordService.page(new RecordQueryRequest());
        assertEquals(1L, activePage.getTotal());
        assertEquals(keepId, activePage.getList().get(0).getId());

        List<RecordExportRow> exportRows = recordService.listForExport(new RecordQueryRequest());
        assertEquals(1, exportRows.size());
        assertEquals("保留支出", exportRows.get(0).getRemark());

        // 2) 预算、统计、成就、小金库上月结余均剔除软删除记录
        BudgetVO budgetAfterDelete = budgetService.getOverview(currentMonth.toString());
        assertAmount("80.00", budgetAfterDelete.getUsedAmount());

        MonthlyOverviewVO overviewAfterDelete = analyticsService.overview(currentMonth.toString());
        assertAmount("80.00", overviewAfterDelete.getTotalExpense());

        UserAchievementVO achievementAfterDelete = achievementService.getUserAchievements();
        assertEquals(1L, achievementAfterDelete.getTotalRecords());

        assertAmount("400.00", vaultService.summary().getLastMonthSurplus());

        // 3) 后台概览同步剔除
        UserContext.setCurrentUser(1L, 1);
        AdminOverviewVO adminAfterDelete = adminService.overview();
        assertEquals(adminRecordsBefore - 2, adminAfterDelete.getTotalRecords());
        loginAs(userId);

        // 4) 回收站可查且含 deletedAt
        PageVO<RecordVO> trashPage = recordService.pageTrash(1, 10);
        assertEquals(2L, trashPage.getTotal());
        assertNotNull(trashPage.getList().get(0).getDeletedAt());

        // 5) 恢复后重新计入所有口径
        recordService.restore(trashId);
        recordService.restore(prevId);

        assertEquals(0L, recordService.pageTrash(1, 10).getTotal());
        assertEquals(3L, recordService.page(new RecordQueryRequest()).getTotal());
        assertAmount("200.00", budgetService.getOverview(currentMonth.toString()).getUsedAmount());
        assertAmount("200.00", analyticsService.overview(currentMonth.toString()).getTotalExpense());
        assertEquals(3L, achievementService.getUserAchievements().getTotalRecords());
        assertAmount("300.00", vaultService.summary().getLastMonthSurplus());

        UserContext.setCurrentUser(1L, 1);
        assertEquals(adminRecordsBefore, adminService.overview().getTotalRecords());
    }

    @Test
    @DisplayName("彻底删除与清空回收站会物理删库并清理凭证文件，他人越权操作回收站返回 403")
    void permanentDeleteClearTrashAndForbiddenCrossUserAccess() {
        Long ownerId = newUser();

        MockMultipartFile png = new MockMultipartFile("file", "ticket.png", "image/png", VALID_PNG);
        ReceiptUploadVO upload1 = recordService.uploadReceipt(png);
        ReceiptUploadVO upload2 = recordService.uploadReceipt(
                new MockMultipartFile("file", "bill.jpg", "image/jpeg", VALID_JPEG));

        RecordSaveRequest req1 = recordRequest(1L, "28.50", LocalDate.now(), "带凭证账单1");
        req1.setReceiptPath(upload1.getReceiptPath());
        Long id1 = recordService.create(req1);

        RecordSaveRequest req2 = recordRequest(2L, "15.00", LocalDate.now(), "带凭证账单2");
        req2.setReceiptPath(upload2.getReceiptPath());
        Long id2 = recordService.create(req2);

        // 移入回收站
        recordService.delete(id1);
        recordService.delete(id2);

        // 切换其他用户：尝试恢复、彻底删除、访问他人凭证、关联他人凭证 -> 全部 403
        newUser();
        expectError(403, () -> recordService.restore(id1));
        expectError(403, () -> recordService.permanentDelete(id1));
        expectError(403, () -> recordService.loadReceipt(upload1.getReceiptPath()));

        RecordSaveRequest hijack = recordRequest(1L, "9.90", LocalDate.now(), "尝试盗用凭证");
        hijack.setReceiptPath(upload1.getReceiptPath());
        expectError(403, () -> recordService.create(hijack));

        // 切回本人：单条彻底删除并清理对应凭证
        loginAs(ownerId);
        recordService.permanentDelete(id1);
        assertNull(recordMapper.selectTrashById(id1));
        expectError(404, () -> recordService.loadReceipt(upload1.getReceiptPath()));

        // 清空回收站并清理剩余凭证
        recordService.clearTrash();
        assertEquals(0L, recordService.pageTrash(1, 10).getTotal());
        assertNull(recordMapper.selectTrashById(id2));
        expectError(404, () -> recordService.loadReceipt(upload2.getReceiptPath()));
    }

    @Test
    @DisplayName("消费凭证上传严格校验格式/大小/魔数，拦截路径穿越，且支持更新时移除凭证")
    void receiptUploadValidationPathTraversalDefenseAndRemoveOnUpdate() throws Exception {
        Long userId = newUser();

        // 合法 WEBP 上传并鉴权读取
        MockMultipartFile webp = new MockMultipartFile("file", "receipt.webp", "image/webp", VALID_WEBP);
        ReceiptUploadVO uploaded = recordService.uploadReceipt(webp);
        assertTrue(uploaded.getReceiptPath().startsWith("u" + userId + "_"));
        assertTrue(uploaded.getReceiptPath().endsWith(".webp"));
        assertEquals("/api/v1/records/receipts/" + uploaded.getReceiptPath(), uploaded.getPreviewUrl());

        ReceiptStorageService.ReceiptResource loaded = recordService.loadReceipt(uploaded.getReceiptPath());
        assertEquals(MediaType.parseMediaType("image/webp"), loaded.mediaType());
        assertArrayEquals(VALID_WEBP, loaded.resource().getContentAsByteArray());

        // 非法扩展名、伪造魔数、超 5MB、空文件均拒绝 (400)
        expectError(400, () -> recordService.uploadReceipt(
                new MockMultipartFile("file", "bad.svg", "image/svg+xml", "<svg/>".getBytes())));
        expectError(400, () -> recordService.uploadReceipt(
                new MockMultipartFile("file", "spoof.png", "image/png", "not-a-real-png".getBytes())));
        expectError(400, () -> recordService.uploadReceipt(
                new MockMultipartFile("file", "empty.png", "image/png", new byte[0])));
        byte[] oversized = new byte[5 * 1024 * 1024 + 16];
        System.arraycopy(VALID_PNG, 0, oversized, 0, VALID_PNG.length);
        expectError(400, () -> recordService.uploadReceipt(
                new MockMultipartFile("file", "huge.png", "image/png", oversized)));

        // 路径穿越攻击防护 (400)
        expectError(400, () -> recordService.loadReceipt("../secret.png"));
        expectError(400, () -> recordService.loadReceipt("..\\secret.png"));
        expectError(400, () -> recordService.loadReceipt("u" + userId + "/escape.png"));
        RecordSaveRequest traversalReq = recordRequest(1L, "12.00", LocalDate.now(), "穿越测试");
        traversalReq.setReceiptPath("../etc/passwd");
        expectError(400, () -> recordService.create(traversalReq));

        // 绑定凭证后，更新账单传 receiptPath=null 可清空数据库字段并清理无引用文件
        RecordSaveRequest withReceipt = recordRequest(1L, "19.90", LocalDate.now(), "带凭证");
        withReceipt.setReceiptPath(uploaded.getReceiptPath());
        Long recordId = recordService.create(withReceipt);

        BizRecord created = recordMapper.selectById(recordId);
        assertEquals(uploaded.getReceiptPath(), created.getReceiptPath());

        RecordSaveRequest clearReceipt = recordRequest(1L, "19.90", LocalDate.now(), "移除凭证");
        clearReceipt.setReceiptPath(null);
        recordService.update(recordId, clearReceipt);

        BizRecord updated = recordMapper.selectById(recordId);
        assertNull(updated.getReceiptPath());
        expectError(404, () -> recordService.loadReceipt(uploaded.getReceiptPath()));
    }
}
