package com.rainan.ledger.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_ai_default_config")
public class SysAiDefaultConfig {

    public static final Long SINGLETON_ID = 1L;

    @TableId(type = IdType.INPUT)
    private Long id;

    /**
     * 是否启用全站默认：1-启用，0-停用
     */
    private Integer enabled;

    private String baseUrl;

    private String apiKey;

    private String modelName;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
