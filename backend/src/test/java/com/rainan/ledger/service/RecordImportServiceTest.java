package com.rainan.ledger.service;

import com.rainan.ledger.dto.CategorySaveRequest;
import com.rainan.ledger.dto.RecordQueryRequest;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.support.ServiceTestSupport;
import com.rainan.ledger.vo.PageVO;
import com.rainan.ledger.vo.RecordImportResultVO;
import com.rainan.ledger.vo.RecordVO;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecordImportServiceTest extends ServiceTestSupport {

    @Autowired
    private RecordImportService recordImportService;
    @Autowired
    private CategoryService categoryService;

    private Long createCustomExpenseCategory(String name) {
        CategorySaveRequest req = new CategorySaveRequest();
        req.setName(name);
        req.setType(1);
        req.setIcon("HeartPulse");
        req.setColor("#D47A55");
        req.setSortOrder(50);
        return categoryService.createCustom(req);
    }

    private byte[] buildXlsx(List<Object[]> rows, boolean useExcelDateForRow2) throws IOException {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("账单导入模板");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("消费日期(YYYY-MM-DD)");
            header.createCell(1).setCellValue("支出分类");
            header.createCell(2).setCellValue("金额");
            header.createCell(3).setCellValue("消费标签");
            header.createCell(4).setCellValue("备注");

            CellStyle dateStyle = wb.createCellStyle();
            DataFormat fmt = wb.createDataFormat();
            dateStyle.setDataFormat(fmt.getFormat("yyyy-mm-dd"));

            for (int i = 0; i < rows.size(); i++) {
                Row row = sheet.createRow(i + 1);
                Object[] cols = rows.get(i);
                for (int c = 0; c < cols.length; c++) {
                    Object val = cols[c];
                    if (val == null) {
                        continue;
                    }
                    Cell cell = row.createCell(c);
                    if (c == 0 && useExcelDateForRow2 && i == 1 && val instanceof LocalDate localDate) {
                        cell.setCellValue(DateUtil.getExcelDate(localDate));
                        cell.setCellStyle(dateStyle);
                    } else if (val instanceof Number num) {
                        cell.setCellValue(num.doubleValue());
                    } else {
                        cell.setCellValue(val.toString());
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    @Test
    @DisplayName("下载导入模板包含标准双工作表与当前用户自定义分类说明")
    void downloadImportTemplateContainsExpectedSheetsAndCustomCategory() throws IOException {
        newUser();
        createCustomExpenseCategory("宠物开销");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        recordImportService.writeImportTemplate(out);
        byte[] bytes = out.toByteArray();
        assertTrue(bytes.length > 0);

        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertEquals(2, wb.getNumberOfSheets());
            assertEquals("账单导入模板", wb.getSheetName(0));
            assertEquals("填写说明", wb.getSheetName(1));
            assertEquals("消费日期(YYYY-MM-DD)", wb.getSheetAt(0).getRow(0).getCell(0).getStringCellValue());
            assertEquals("支出分类", wb.getSheetAt(0).getRow(0).getCell(1).getStringCellValue());
            assertEquals("金额", wb.getSheetAt(0).getRow(0).getCell(2).getStringCellValue());

            String categoryGuide = wb.getSheetAt(1).getRow(2).getCell(1).getStringCellValue();
            assertTrue(categoryGuide.contains("餐饮美食"));
            assertTrue(categoryGuide.contains("宠物开销"));
        }
    }

    @Test
    @DisplayName("正常批量导入支持系统与自定义支出分类、Excel 日期单元格及空行跳过")
    void importValidExcelWithCustomCategoryAndDateCell() throws IOException {
        Long userId = newUser();
        Long customCatId = createCustomExpenseCategory("宠物开销");

        byte[] xlsx = buildXlsx(List.of(
                new Object[]{"2026-12-01", "餐饮美食", 18.50, "刚需", "二食堂麻辣烫"},
                new Object[]{LocalDate.of(2026, 12, 2), "宠物开销", 42.80, "", "买猫粮"},
                new Object[]{null, null, null, null, null}
        ), true);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "bills.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                xlsx);

        RecordImportResultVO result = recordImportService.importExcel(file);
        assertTrue(Boolean.TRUE.equals(result.getSuccess()));
        assertEquals(2, result.getTotalRows());
        assertEquals(2, result.getImportedCount());
        assertEquals(0, result.getErrorCount());
        assertTrue(result.getErrors().isEmpty());

        PageVO<RecordVO> page = recordService.page(new RecordQueryRequest());
        assertEquals(2L, page.getTotal());

        RecordVO newer = page.getList().get(0);
        assertEquals(LocalDate.of(2026, 12, 2), newer.getRecordDate());
        assertEquals(customCatId, newer.getCategoryId());
        assertMoney("42.80", newer.getAmount());
        assertNull(newer.getMoodTag());
        assertNull(newer.getReceiptPath());
        assertEquals(3, newer.getSource());

        BizRecord rawOlder = recordMapper.selectById(page.getList().get(1).getId());
        assertEquals(userId, rawOlder.getUserId());
        assertEquals(1, rawOlder.getType());
        assertEquals(0, rawOlder.getDeleted());
        assertEquals("刚需", rawOlder.getMoodTag());
        assertEquals(3, rawOlder.getSource());
    }

    @Test
    @DisplayName("存在非法日期、负金额、不存在或他人私有分类等错误时返回完整错误行并整批拒绝入库")
    void importWithInvalidRowsReturnsErrorsAndInsertsNothing() throws IOException {
        // 用户 A 创建私有分类
        newUser();
        createCustomExpenseCategory("A专属分类");

        // 切换用户 B 进行导入
        newUser();
        byte[] xlsx = buildXlsx(List.of(
                new Object[]{"2026-12-01", "餐饮美食", 16.50, "刚需", "合法行（整批失败时不应入库）"},
                new Object[]{"2026-02-30", "餐饮美食", 15.00, "", "非法日期"},
                new Object[]{"2026-12-02", "餐饮美食", -10.00, "", "负金额"},
                new Object[]{"2026-12-03", "不存在的分类", 20.00, "", "不存在分类"},
                new Object[]{"2026-12-04", "A专属分类", 25.00, "", "越权引用他人分类"},
                new Object[]{"2026-12-05", "餐饮美食", 12.345, "乱买", "超两位小数且非法标签"}
        ), false);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "invalid_bills.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                xlsx);

        RecordImportResultVO result = recordImportService.importExcel(file);
        assertFalse(Boolean.TRUE.equals(result.getSuccess()));
        assertEquals(6, result.getTotalRows());
        assertEquals(0, result.getImportedCount());
        assertEquals(5, result.getErrorCount());
        assertEquals(5, result.getErrors().size());
        assertEquals(3, result.getErrors().get(0).getRowNum());
        assertEquals(4, result.getErrors().get(1).getRowNum());
        assertEquals(5, result.getErrors().get(2).getRowNum());
        assertEquals(6, result.getErrors().get(3).getRowNum());
        assertEquals(7, result.getErrors().get(4).getRowNum());

        // 原子性验证：连第 2 行合法数据也未入库
        assertEquals(0L, recordService.page(new RecordQueryRequest()).getTotal());

        // 空文件、非法扩展名与无数据行模板均返回 400
        expectError(400, () -> recordImportService.importExcel(
                new MockMultipartFile("file", "empty.xlsx", "application/octet-stream", new byte[0])));
        expectError(400, () -> recordImportService.importExcel(
                new MockMultipartFile("file", "bad.csv", "text/csv", "a,b,c".getBytes())));
        byte[] headerOnly = buildXlsx(List.of(), false);
        expectError(400, () -> recordImportService.importExcel(
                new MockMultipartFile("file", "header_only.xlsx", "application/octet-stream", headerOnly)));
    }
}
