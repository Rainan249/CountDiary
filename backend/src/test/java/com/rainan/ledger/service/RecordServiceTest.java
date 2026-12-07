package com.rainan.ledger.service;

import com.rainan.ledger.dto.RecordQueryRequest;
import com.rainan.ledger.dto.RecordSaveRequest;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.support.ServiceTestSupport;
import com.rainan.ledger.vo.PageVO;
import com.rainan.ledger.vo.RecordVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class RecordServiceTest extends ServiceTestSupport {

    @Test
    @DisplayName("日常流水拒绝收入类分类")
    void createWithIncomeCategoryIsRejected() {
        newUser();
        RecordSaveRequest request = recordRequest(11L, "10.00", LocalDate.now(), "生活费入账");
        expectError(400, () -> recordService.create(request));
    }

    @Test
    @DisplayName("手动记一笔支出后写入 type=1、source=0")
    void createMarksManualExpense() {
        Long userId = newUser();
        LocalDate date = LocalDate.now().minusDays(1);

        Long id = recordService.create(recordRequest(1L, "23.45", date, "食堂午餐"));

        BizRecord saved = recordMapper.selectById(id);
        assertNotNull(saved);
        assertEquals(userId, saved.getUserId());
        assertEquals(1L, saved.getCategoryId());
        assertEquals(1, saved.getType().intValue());
        assertEquals(0, saved.getSource().intValue());
        assertAmount("23.45", saved.getAmount());
        assertEquals(date, saved.getRecordDate());
        assertEquals("食堂午餐", saved.getRemark());
    }

    @Test
    @DisplayName("日期区间 + 分类 + 关键词 多条件查询只命中目标账单")
    void queryWithDateRangeCategoryAndKeyword() {
        Long userId = newUser();
        insertExpense(userId, 1L, "12.50", LocalDate.of(2026, 1, 5), "食堂午餐");
        insertExpense(userId, 1L, "30.00", LocalDate.of(2026, 1, 6), "食堂晚餐");
        insertExpense(userId, 3L, "15.00", LocalDate.of(2026, 1, 20), "地铁通勤");
        insertExpense(userId, 1L, "18.00", LocalDate.of(2026, 2, 2), "食堂午餐");

        RecordQueryRequest query = new RecordQueryRequest();
        query.setStartDate(LocalDate.of(2026, 1, 1));
        query.setEndDate(LocalDate.of(2026, 1, 10));
        query.setCategoryId(1L);
        query.setKeyword("午餐");

        PageVO<RecordVO> page = recordService.page(query);

        assertEquals(Long.valueOf(1L), page.getTotal());
        assertEquals(1, page.getList().size());
        RecordVO record = page.getList().get(0);
        assertAmount("12.50", record.getAmount());
        assertEquals("食堂午餐", record.getRemark());
        assertEquals(LocalDate.of(2026, 1, 5), record.getRecordDate());
    }

    @Test
    @DisplayName("用户不能修改或删除其他用户的账单")
    void updateOrDeleteAnotherUsersRecordIsForbidden() {
        Long ownerId = newUser();
        Long recordId = recordService.create(recordRequest(1L, "50.00", LocalDate.now(), "A 的账单"));

        newUser();
        RecordSaveRequest update = recordRequest(2L, "60.00", LocalDate.now(), "B 想改");
        expectError(403, () -> recordService.update(recordId, update));
        expectError(403, () -> recordService.delete(recordId));

        BizRecord untouched = recordMapper.selectById(recordId);
        assertNotNull(untouched);
        assertEquals(ownerId, untouched.getUserId());
        assertEquals(1L, untouched.getCategoryId());
        assertAmount("50.00", untouched.getAmount());
    }
}
