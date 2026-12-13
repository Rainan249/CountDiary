package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecordImportResultVO {

    private Boolean success;
    private Integer totalRows;
    private Integer importedCount;
    private Integer errorCount;
    private List<RecordImportErrorVO> errors;
}
