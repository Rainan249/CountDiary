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
    private LocalDateTime createdAt;

    public static UserVO from(SysUser user) {
        Integer role = user.getRole() == null ? 0 : user.getRole();
        return new UserVO(user.getId(), user.getUsername(), user.getNickname(), role, user.getCreatedAt());
    }
}
