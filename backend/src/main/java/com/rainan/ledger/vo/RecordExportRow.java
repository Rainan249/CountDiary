package com.rainan.ledger.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;

/**
 * EasyExcel 导出行；列顺序固定：日期、收支类型、分类、金额、来源、备注。
 */
@Data
public class RecordExportRow {

    @ExcelProperty("日期")
    private String date;

    @ExcelProperty("收支类型")
    private String typeName;

    @ExcelProperty("分类")
    private String categoryName;

    @ExcelProperty("金额")
    private BigDecimal amount;

    @ExcelProperty("来源")
    private String sourceName;

    @ExcelProperty("备注")
    private String remark;
}
