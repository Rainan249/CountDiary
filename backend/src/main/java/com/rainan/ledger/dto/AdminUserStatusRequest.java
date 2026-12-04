package com.rainan.ledger.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminUserStatusRequest {

    /**
     * 1-启用，0-禁用
     */
    @NotNull(message = "账号状态不能为空")
    @Min(value = 0, message = "账号状态仅支持 0 或 1")
    @Max(value = 1, message = "账号状态仅支持 0 或 1")
    private Integer status;
}
