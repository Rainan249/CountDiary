package com.rainan.ledger.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("biz_category")
public class BizCategory {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    /**
     * 收支类型：1-支出，2-收入
     */
    private Integer type;

    private String icon;

    private String color;

    private Integer sortOrder;
}
