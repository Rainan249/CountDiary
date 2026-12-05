package com.rainan.ledger.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminUserUpdateRequest {

    @NotBlank(message = "昵称不能为空")
    @Size(max = 32, message = "昵称最长32个字符")
    private String nickname;

    @NotNull(message = "角色不能为空")
    @Min(value = 0, message = "角色仅支持 0 或 1")
    @Max(value = 1, message = "角色仅支持 0 或 1")
    private Integer role;
}
