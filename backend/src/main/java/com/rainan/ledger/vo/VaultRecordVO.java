package com.rainan.ledger.vo;

import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.entity.BizVaultRecord;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class VaultRecordVO {

    private Long id;
    private Long goalId;
    private String goalName;
    private Integer type;
    private String sourceTag;
    private BigDecimal amount;
    private LocalDate recordDate;
    private String remark;
    private LocalDateTime createdAt;

    public static VaultRecordVO from(BizVaultRecord record, Long goalId, String goalName) {
        return new VaultRecordVO(
                record.getId(),
                goalId,
                goalName,
                record.getType(),
                record.getSourceTag(),
                LedgerMath.money(record.getAmount()),
                record.getRecordDate(),
                record.getRemark(),
                record.getCreatedAt());
    }
}
