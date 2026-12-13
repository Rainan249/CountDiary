package com.rainan.ledger.vo;

import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.BizRecord;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class RecordVO {

    private Long id;
    private Long categoryId;
    private String categoryName;
    private String categoryIcon;
    private String categoryColor;
    private Integer type;
    private BigDecimal amount;
    private LocalDate recordDate;
    private String remark;
    private String moodTag;
    private String receiptPath;
    private Integer source;
    private LocalDateTime createdAt;
    private LocalDateTime deletedAt;

    public static RecordVO from(BizRecord record, BizCategory category) {
        return new RecordVO(
                record.getId(),
                record.getCategoryId(),
                category != null ? category.getName() : "",
                category != null ? category.getIcon() : "",
                category != null ? category.getColor() : "",
                record.getType(),
                LedgerMath.money(record.getAmount()),
                record.getRecordDate(),
                record.getRemark(),
                record.getMoodTag(),
                record.getReceiptPath(),
                record.getSource(),
                record.getCreatedAt(),
                record.getDeletedAt());
    }
}
