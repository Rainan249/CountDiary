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
    private String role;
    private Integer status;
    private LocalDateTime lastActiveAt;
    private LocalDateTime createdAt;

    public static UserVO from(SysUser user) {
        String role = user.getRole() == null || user.getRole().isBlank() ? "USER" : user.getRole();
        return new UserVO(user.getId(), user.getUsername(), user.getNickname(), role,
                user.getStatus() == null ? 1 : user.getStatus(),
                user.getLastActiveAt(), user.getCreatedAt());
    }
}
