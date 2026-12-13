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

    /**
     * 所属用户ID：NULL 表示系统分类，非空表示该用户创建的自定义分类
     */
    private Long userId;

    /**
     * 是否核心内置系统分类：1-内置不可删除，0-可管理
     */
    private Integer isSystem;

    private String name;

    /**
     * 收支类型：1-支出，2-收入
     */
    private Integer type;

    private String icon;

    private String color;

    private Integer sortOrder;
}
