package com.rainan.ledger.vo;

import com.rainan.ledger.common.LedgerMath;
import com.rainan.ledger.entity.BizCategory;
import com.rainan.ledger.entity.BizRecurringTemplate;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class TemplateVO {

    private Long id;
    private Long categoryId;
    private String categoryName;
    private String categoryColor;
    private String title;
    private BigDecimal amount;
    private Integer billingDay;
    private Integer autoGenerate;
    private String lastGeneratedMonth;
    private String remark;

    public static TemplateVO from(BizRecurringTemplate template, BizCategory category) {
        return new TemplateVO(
                template.getId(),
                template.getCategoryId(),
                category != null ? category.getName() : "",
                category != null ? category.getColor() : "",
                template.getTitle(),
                LedgerMath.money(template.getAmount()),
                template.getBillingDay(),
                template.getAutoGenerate(),
                template.getLastGeneratedMonth(),
                template.getRemark());
    }
}
