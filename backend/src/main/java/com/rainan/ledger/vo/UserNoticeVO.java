package com.rainan.ledger.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class UserNoticeVO {

    private Long id;
    private String content;
    private Integer isRead;
    private LocalDateTime createdAt;
}
