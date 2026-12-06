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

/**
 * 小金库流水：与日常消费流水物理隔离，只记录存入 / 取出。
 */
@Data
@TableName("biz_vault_record")
public class BizVaultRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /**
     * 所属心愿目标 ID；存量数据由启动迁移挂到默认目标。
     */
    private Long goalId;

    /**
     * 类型：1-存入，2-取出/心愿兑换
     */
    private Integer type;

    /**
     * 来源标签：兼职奖学金 / 月末结余转入 / 红包回血 / 其他存入 / 心愿支取
     */
    private String sourceTag;

    private BigDecimal amount;

    private LocalDate recordDate;

    /**
     * 月末结余转入月份（YYYY-MM），用于幂等防重；普通流水为 null。
     */
    private String transferMonth;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
