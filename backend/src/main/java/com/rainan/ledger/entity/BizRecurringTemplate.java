package com.rainan.ledger.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_recurring_template")
public class BizRecurringTemplate {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long categoryId;

    /**
     * 固定支出名称（如：校园网月租、话费）
     */
    private String title;

    private BigDecimal amount;

    /**
     * 每月扣款日（1-31）
     */
    private Integer billingDay;

    /**
     * 是否开启定时自动入账：0-仅手动触发，1-自动生成
     */
    private Integer autoGenerate;

    /**
     * 最近一次自动生成月份（YYYY-MM，用于定时任务幂等防重）
     */
    private String lastGeneratedMonth;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
