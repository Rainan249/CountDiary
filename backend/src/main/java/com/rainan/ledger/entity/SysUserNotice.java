package com.rainan.ledger.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_user_notice")
public class SysUserNotice {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String content;

    private Integer isRead;

    private LocalDateTime createdAt;
}
