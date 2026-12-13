package com.rainan.ledger.service;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.ExcelWriter;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.enums.CellDataTypeEnum;
import com.alibaba.excel.event.AnalysisEventListener;
import com.alibaba.excel.exception.ExcelAnalysisException;
import com.alibaba.excel.exception.ExcelCommonException;
import com.alibaba.excel.metadata.Cell;
import com.alibaba.excel.metadata.data.ReadCellData;
import com.alibaba.excel.write.metadata.WriteSheet;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.BizRecord;
import com.rainan.ledger.mapper.BizRecordMapper;
import com.rainan.ledger.vo.RecordImportErrorVO;
import com.rainan.ledger.vo.RecordImportGuideRow;
import com.rainan.ledger.vo.RecordImportResultVO;
import com.rainan.ledger.vo.RecordImportTemplateRow;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.DateUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecordImportService {

    public static final int MAX_IMPORT_ROWS = 2000;
    public static final int MAX_RETURNED_ERRORS = 50;
    public static final long MAX_FILE_SIZE = 5L * 1024 * 1024;
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999.99");
    private static final double MIN_EXCEL_DATE_SERIAL = 25569.0; // 1970-01-01
    private static final double MAX_EXCEL_DATE_SERIAL = 73050.0; // 2100-01-01
    private static final Set<String> VALID_MOOD_TAGS = Set.of("刚需", "社交", "犒劳", "冲动");

    private static final List<DateTimeFormatter> DATE_FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu/MM/dd").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu-M-d").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu/M/d").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu/MM/dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT)
    );

    private final CategoryService categoryService;
    private final BizRecordMapper recordMapper;
    private final UserActivityService userActivityService;

    /**
     * 使用 EasyExcel 流式写出标准账单导入模板（含示例行与当前用户可用分类说明）。
     */
    public void writeImportTemplate(OutputStream outputStream) {
        Long userId = UserContext.requireCurrentUserId();
        List<BizCategory> categories = categoryService.listAccessibleByType(userId, 1);
        String firstCategory = categories.isEmpty() ? "餐饮美食" : categories.get(0).getName();
        String secondCategory = categories.size() > 1 ? categories.get(1).getName() : firstCategory;
        String availableCategoryText = categories.stream()
                .map(BizCategory::getName)
                .collect(Collectors.joining("、"));

        LocalDate today = LocalDate.now();
        List<RecordImportTemplateRow> sampleRows = List.of(
                new RecordImportTemplateRow(
                        today.toString(),
                        firstCategory,
                        new BigDecimal("16.50"),
                        "刚需",
                        "示例：一食堂牛肉面（导入前可修改或删除示例行）"),
                new RecordImportTemplateRow(
                        today.minusDays(1).toString(),
                        secondCategory,
                        new BigDecimal("12.00"),
                        "犒劳",
                        "示例：冰美式")
        );

        List<RecordImportGuideRow> guideRows = List.of(
                new RecordImportGuideRow("消费日期(YYYY-MM-DD)", "必填，推荐使用 YYYY-MM-DD 格式（如 2026-12-01），也支持标准 Excel 日期单元格。"),
                new RecordImportGuideRow("支出分类", "必填，须与当前账号可用的支出分类名称完全一致：" + availableCategoryText),
                new RecordImportGuideRow("金额", "必填，必须大于 0、不超过 99999999.99，且最多保留 2 位小数。"),
                new RecordImportGuideRow("消费标签", "可选，留空或填写以下之一：刚需、社交、犒劳、冲动。"),
                new RecordImportGuideRow("备注", "可选，最多 200 个字符。"),
                new RecordImportGuideRow("导入规则", "支持 .xlsx / .xls，大小 <= 5MB，单次最多 2000 行；采用全量校验原子入库，任意行有误时整批不入库。")
        );

        try (ExcelWriter writer = EasyExcel.write(outputStream).autoCloseStream(false).build()) {
            WriteSheet templateSheet = EasyExcel.writerSheet(0, "账单导入模板")
                    .head(RecordImportTemplateRow.class)
                    .build();
            WriteSheet guideSheet = EasyExcel.writerSheet(1, "填写说明")
                    .head(RecordImportGuideRow.class)
                    .build();
            writer.write(sampleRows, templateSheet);
            writer.write(guideRows, guideSheet);
        }
    }

    /**
     * 批量导入日常支出账单：全量校验，存在任意错误行整批拒绝；全部通过后在同一事务内原子写入。
     */
    @Transactional(rollbackFor = Exception.class)
    public RecordImportResultVO importExcel(MultipartFile file) {
        Long userId = UserContext.requireCurrentUserId();
        validateFile(file);

        List<BizCategory> accessibleCategories = categoryService.listAccessibleByType(userId, 1);
        Map<String, BizCategory> categoryByName = new LinkedHashMap<>();
        for (BizCategory cat : accessibleCategories) {
            categoryByName.putIfAbsent(cat.getName().trim(), cat);
        }

        List<BizRecord> parsedRecords = new ArrayList<>();
        List<RecordImportErrorVO> errors = new ArrayList<>();
        int[] stats = new int[2]; // [0]=totalRows, [1]=errorCount

        try (InputStream inputStream = file.getInputStream()) {
            EasyExcel.read(inputStream, new AnalysisEventListener<Map<Integer, String>>() {
                @Override
                public void invoke(Map<Integer, String> data, AnalysisContext context) {
                    Map<Integer, Cell> cellMap = context.readRowHolder().getCellMap();
                    if (isBlankRow(data, cellMap)) {
                        return;
                    }
                    stats[0] += 1;
                    if (stats[0] > MAX_IMPORT_ROWS) {
                        throw new BusinessException(400, "单次最多导入 " + MAX_IMPORT_ROWS + " 条账单，请分批导入");
                    }

                    int rowNum = context.readRowHolder().getRowIndex() + 1;
                    List<String> rowErrors = new ArrayList<>();

                    LocalDate recordDate = parseDate(cellAt(cellMap, 0), valueAt(data, 0), rowErrors);
                    BizCategory category = parseCategory(cellAt(cellMap, 1), valueAt(data, 1), categoryByName, rowErrors);
                    BigDecimal amount = parseAmount(cellAt(cellMap, 2), valueAt(data, 2), rowErrors);
                    String moodTag = parseMoodTag(cellAt(cellMap, 3), valueAt(data, 3), rowErrors);
                    String remark = parseRemark(cellAt(cellMap, 4), valueAt(data, 4), rowErrors);

                    if (!rowErrors.isEmpty()) {
                        stats[1] += 1;
                        if (errors.size() < MAX_RETURNED_ERRORS) {
                            errors.add(new RecordImportErrorVO(rowNum, String.join("；", rowErrors)));
                        }
                        return;
                    }

                    BizRecord record = new BizRecord();
                    record.setUserId(userId);
                    record.setCategoryId(category.getId());
                    record.setType(1);
                    record.setAmount(LedgerMath.money(amount));
                    record.setRecordDate(recordDate);
                    record.setMoodTag(moodTag);
                    record.setRemark(remark);
                    record.setReceiptPath(null);
                    record.setSource(3);
                    record.setDeleted(0);
                    parsedRecords.add(record);
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                    // 解析完成
                }
            }).sheet(0).headRowNumber(1).doRead();
        } catch (BusinessException e) {
            throw e;
        } catch (ExcelAnalysisException e) {
            if (e.getCause() instanceof BusinessException be) {
                throw be;
            }
            log.warn("Failed to parse imported excel", e);
            throw new BusinessException(400, "Excel 文件解析失败，请确认使用标准 .xlsx 或 .xls 模板");
        } catch (ExcelCommonException | IOException e) {
            log.warn("Failed to read imported excel", e);
            throw new BusinessException(400, "无法读取该 Excel 文件，请确认文件未损坏且为 .xlsx / .xls 格式");
        }

        int totalRows = stats[0];
        int errorCount = stats[1];
        if (totalRows == 0) {
            throw new BusinessException(400, "导入文件中没有有效的账单数据，请先填写至少一行记录");
        }
        if (errorCount > 0) {
            return new RecordImportResultVO(false, totalRows, 0, errorCount, errors);
        }

        for (BizRecord record : parsedRecords) {
            recordMapper.insert(record);
        }
        userActivityService.touch(userId);
        return new RecordImportResultVO(true, totalRows, parsedRecords.size(), 0, List.of());
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请上传需要导入的 Excel 文件");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException(400, "上传文件大小不能超过 5MB");
        }
        String original = file.getOriginalFilename();
        if (original == null || original.isBlank()
                || original.contains("..") || original.contains("/") || original.contains("\\")) {
            throw new BusinessException(400, "上传文件名不合法");
        }
        String lower = original.trim().toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls")) {
            throw new BusinessException(400, "仅支持 .xlsx 或 .xls 格式的 Excel 文件");
        }
    }

    private ReadCellData<?> cellAt(Map<Integer, Cell> cellMap, int index) {
        if (cellMap == null) {
            return null;
        }
        Cell cell = cellMap.get(index);
        return cell instanceof ReadCellData<?> readCell ? readCell : null;
    }

    private String valueAt(Map<Integer, String> data, int index) {
        if (data == null) {
            return null;
        }
        return data.get(index);
    }

    private boolean isBlankRow(Map<Integer, String> data, Map<Integer, Cell> cellMap) {
        for (int i = 0; i < 5; i++) {
            String raw = extractText(cellAt(cellMap, i), valueAt(data, i));
            if (raw != null && !raw.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private String extractText(ReadCellData<?> cell, String fallback) {
        if (cell != null && cell.getType() != null && cell.getType() != CellDataTypeEnum.EMPTY) {
            if (cell.getType() == CellDataTypeEnum.STRING && cell.getStringValue() != null) {
                return cell.getStringValue().trim();
            }
            if (cell.getType() == CellDataTypeEnum.NUMBER && cell.getNumberValue() != null) {
                return cell.getNumberValue().stripTrailingZeros().toPlainString();
            }
            if (cell.getType() == CellDataTypeEnum.BOOLEAN && cell.getBooleanValue() != null) {
                return cell.getBooleanValue().toString();
            }
        }
        return fallback == null ? null : fallback.trim();
    }

    private LocalDate parseDate(ReadCellData<?> cell, String fallback, List<String> rowErrors) {
        if (cell != null && cell.getType() == CellDataTypeEnum.NUMBER && cell.getNumberValue() != null) {
            double serial = cell.getNumberValue().doubleValue();
            if (serial >= MIN_EXCEL_DATE_SERIAL && serial <= MAX_EXCEL_DATE_SERIAL && DateUtil.isValidExcelDate(serial)) {
                return DateUtil.getLocalDateTime(serial).toLocalDate();
            }
            rowErrors.add("消费日期格式不正确，请使用 YYYY-MM-DD");
            return null;
        }
        String text = extractText(cell, fallback);
        if (text == null || text.isBlank()) {
            rowErrors.add("消费日期不能为空");
            return null;
        }
        for (DateTimeFormatter formatter : DATE_FORMATTERS) {
            try {
                return LocalDate.parse(text, formatter);
            } catch (DateTimeParseException ignored) {
                // 尝试下一种格式
            }
        }
        rowErrors.add("消费日期格式不正确（" + text + "），请使用 YYYY-MM-DD");
        return null;
    }

    private BizCategory parseCategory(ReadCellData<?> cell, String fallback,
                                      Map<String, BizCategory> categoryByName, List<String> rowErrors) {
        String text = extractText(cell, fallback);
        if (text == null || text.isBlank()) {
            rowErrors.add("支出分类不能为空");
            return null;
        }
        BizCategory matched = categoryByName.get(text);
        if (matched == null) {
            rowErrors.add("支出分类「" + text + "」不存在或不可用");
            return null;
        }
        return matched;
    }

    private BigDecimal parseAmount(ReadCellData<?> cell, String fallback, List<String> rowErrors) {
        BigDecimal value = null;
        if (cell != null && cell.getType() == CellDataTypeEnum.NUMBER && cell.getNumberValue() != null) {
            value = cell.getNumberValue();
        } else {
            String text = extractText(cell, fallback);
            if (text == null || text.isBlank()) {
                rowErrors.add("金额不能为空");
                return null;
            }
            try {
                value = new BigDecimal(text);
            } catch (NumberFormatException e) {
                rowErrors.add("金额格式不正确（" + text + "）");
                return null;
            }
        }
        if (value.compareTo(BigDecimal.ZERO) <= 0) {
            rowErrors.add("金额必须大于 0");
            return null;
        }
        if (value.compareTo(MAX_AMOUNT) > 0) {
            rowErrors.add("金额不能超过 99999999.99");
            return null;
        }
        if (value.stripTrailingZeros().scale() > 2) {
            rowErrors.add("金额最多保留 2 位小数");
            return null;
        }
        return value;
    }

    private String parseMoodTag(ReadCellData<?> cell, String fallback, List<String> rowErrors) {
        String text = extractText(cell, fallback);
        if (text == null || text.isBlank()) {
            return null;
        }
        if (!VALID_MOOD_TAGS.contains(text)) {
            rowErrors.add("消费标签「" + text + "」不合法，仅支持：刚需、社交、犒劳、冲动");
            return null;
        }
        return text;
    }

    private String parseRemark(ReadCellData<?> cell, String fallback, List<String> rowErrors) {
        String text = extractText(cell, fallback);
        if (text == null || text.isBlank()) {
            return "";
        }
        if (text.length() > 200) {
            rowErrors.add("备注长度不能超过 200 个字符");
            return "";
        }
        return text;
    }
}
