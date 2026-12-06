package com.rainan.ledger.vo;

import com.rainan.ledger.entity.SysUser;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class UserVO {

    private Long id;
    private String username;
    private String nickname;
    private Integer role;
    private Integer status;
    private Integer activeDays;
    private Integer streakDays;
    private LocalDateTime lastActiveAt;
    private LocalDateTime createdAt;

    public static UserVO from(SysUser user) {
        Integer role = user.getRole() != null && user.getRole() == 1 ? 1 : 0;
        return new UserVO(user.getId(), user.getUsername(), user.getNickname(), role,
                user.getStatus() == null ? 1 : user.getStatus(),
                user.getActiveDays() == null ? 0 : user.getActiveDays(),
                user.getStreakDays() == null ? 0 : user.getStreakDays(),
                user.getLastActiveAt(), user.getCreatedAt());
    }
}
