package com.rainan.ledger.vo;

import com.rainan.ledger.entity.BizCategory;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class CategoryVO {

    private Long id;
    private String name;
    private Integer type;
    private String icon;
    private String color;
    private Integer sortOrder;

    public static CategoryVO from(BizCategory category) {
        return new CategoryVO(category.getId(), category.getName(), category.getType(),
                category.getIcon(), category.getColor(), category.getSortOrder());
    }
}
