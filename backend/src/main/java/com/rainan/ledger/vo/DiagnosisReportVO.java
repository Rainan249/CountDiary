package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class DiagnosisReportVO {

    private Long reportId;
    private String targetMonth;
    private String content;
    private LocalDateTime createdAt;
}
