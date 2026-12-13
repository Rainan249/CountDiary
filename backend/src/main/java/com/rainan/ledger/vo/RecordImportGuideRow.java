package com.rainan.ledger.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecordImportGuideRow {

    @ColumnWidth(22)
    @ExcelProperty("字段 / 项目")
    private String item;

    @ColumnWidth(68)
    @ExcelProperty("填写说明")
    private String rule;
}
