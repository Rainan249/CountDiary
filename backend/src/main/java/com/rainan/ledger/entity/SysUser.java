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
@TableName("sys_user")
public class SysUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String password;

    private String nickname;

    /**
     * 角色：0-普通用户，1-管理员
     */
    private Integer role;

    /**
     * 账号状态：1-正常，0-已禁用
     */
    private Integer status;

    /**
     * 最近活跃时间
     */
    private LocalDateTime lastActiveAt;

    /**
     * 累计活跃天数
     */
    private Integer activeDays;

    /**
     * 连续记账天数
     */
    private Integer streakDays;

    /**
     * 令牌版本：修改密码时 +1，使旧 token 失效
     */
    private Integer tokenVersion;

    /**
     * 小金库心愿目标金额
     */
    private BigDecimal vaultGoal;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
