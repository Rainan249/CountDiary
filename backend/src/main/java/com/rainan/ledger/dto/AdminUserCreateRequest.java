package com.rainan.ledger.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminUserCreateRequest {

    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_]{4,32}$", message = "用户名需为4-32位字母、数字或下划线")
    private String username;

    /**
     * 可选，缺省为 123456
     */
    @Size(min = 6, max = 20, message = "密码长度需为6-20位")
    private String password;

    @NotBlank(message = "昵称不能为空")
    @Size(max = 32, message = "昵称最长32个字符")
    private String nickname;

    @NotNull(message = "角色不能为空")
    @Min(value = 0, message = "角色仅支持 0 或 1")
    @Max(value = 1, message = "角色仅支持 0 或 1")
    private Integer role;
}
