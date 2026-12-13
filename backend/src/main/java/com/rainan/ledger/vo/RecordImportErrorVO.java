package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecordImportErrorVO {

    /**
     * Excel 中的 1-based 行号（表头为第 1 行，数据从第 2 行开始）
     */
    private Integer rowNum;

    /**
     * 校验失败原因
     */
    private String reason;
}
