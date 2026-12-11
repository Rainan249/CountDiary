package com.rainan.ledger.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_ai_config")
public class BizAiConfig {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /**
     * 是否主动选用全站默认配置：1-选用，0-个人配置
     */
    private Integer useDefault;

    /**
     * OpenAI 兼容接口地址
     */
    private String baseUrl;

    private String apiKey;

    private String modelName;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
