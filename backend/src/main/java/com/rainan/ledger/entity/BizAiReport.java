package com.rainan.ledger.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_ai_report")
public class BizAiReport {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /**
     * 诊断月份，格式：YYYY-MM
     */
    private String targetMonth;

    /**
     * AI 生成的 Markdown 格式诊断报告
     */
    private String content;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
