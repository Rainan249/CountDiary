package com.rainan.ledger.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 小金库心愿目标：一个目标对应一个独立子账本，流水通过 goal_id 归属。
 */
@Data
@TableName("biz_vault_goal")
public class BizVaultGoal {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String name;

    private BigDecimal targetAmount;

    private String icon;

    private String color;

    private Integer sortOrder;

    /**
     * 状态：1-进行中，2-已归档
     */
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
