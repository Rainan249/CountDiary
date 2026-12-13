package com.rainan.ledger.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * EasyExcel 账单批量导入模板行结构。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecordImportTemplateRow {

    @ColumnWidth(24)
    @ExcelProperty("消费日期(YYYY-MM-DD)")
    private String recordDate;

    @ColumnWidth(16)
    @ExcelProperty("支出分类")
    private String categoryName;

    @ColumnWidth(14)
    @ExcelProperty("金额")
    private BigDecimal amount;

    @ColumnWidth(32)
    @ExcelProperty("消费标签(可选：刚需/社交/犒劳/冲动)")
    private String moodTag;

    @ColumnWidth(28)
    @ExcelProperty("备注(可选)")
    private String remark;
}
