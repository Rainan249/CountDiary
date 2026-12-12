package com.rainan.ledger.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("biz_record")
public class BizRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long categoryId;

    /**
     * 收支类型（冗余字段加速统计）：1-支出，2-收入
     */
    private Integer type;

    private BigDecimal amount;

    /**
     * 实际消费/入账日期（统计口径依据）
     */
    private LocalDate recordDate;

    private String remark;

    /**
     * 消费标签（可选）：刚需 / 社交 / 犒劳 / 冲动
     */
    private String moodTag;

    /**
     * 录入来源：0-手动录入，1-固定模板生成，2-AI助手记账
     */
    private Integer source;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
