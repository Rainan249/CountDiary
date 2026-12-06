package com.rainan.ledger.controller;

import com.rainan.ledger.common.Result;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.VaultGoalCreateRequest;
import com.rainan.ledger.dto.VaultGoalSaveRequest;
import com.rainan.ledger.dto.VaultGoalUpdateRequest;
import com.rainan.ledger.dto.VaultRecordSaveRequest;
import com.rainan.ledger.dto.VaultTransferRequest;
import com.rainan.ledger.service.VaultService;
import com.rainan.ledger.vo.IdVO;
import com.rainan.ledger.vo.VaultGoalVO;
import com.rainan.ledger.vo.VaultSummaryVO;
import com.rainan.ledger.vo.VaultTransferVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/vault")
@RequiredArgsConstructor
public class VaultController {

    private final VaultService vaultService;

    @GetMapping("/summary")
    public Result<VaultSummaryVO> summary() {
        return Result.success(vaultService.summary());
    }

    @GetMapping("/goals")
    public Result<List<VaultGoalVO>> goals() {
        return Result.success(vaultService.listGoals(UserContext.requireCurrentUserId()));
    }

    @PostMapping("/goals")
    public Result<IdVO> createGoal(@Valid @RequestBody VaultGoalCreateRequest request) {
        return Result.success(new IdVO(vaultService.createGoal(request)));
    }

    @PutMapping("/goals/{id}")
    public Result<Void> updateGoal(@PathVariable Long id,
                                   @Valid @RequestBody VaultGoalUpdateRequest request) {
        vaultService.updateGoal(id, request);
        return Result.success();
    }

    @DeleteMapping("/goals/{id}")
    public Result<Void> deleteGoal(@PathVariable Long id) {
        vaultService.deleteGoal(id);
        return Result.success();
    }

    @PostMapping("/records")
    public Result<IdVO> create(@Valid @RequestBody VaultRecordSaveRequest request) {
        return Result.success(new IdVO(vaultService.create(request)));
    }

    @DeleteMapping("/records/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        vaultService.delete(id);
        return Result.success();
    }

    /**
     * 旧版单目标入口，仅保留兼容；前端统一使用 /vault/goals。
     */
    @Deprecated
    @PutMapping("/goal")
    public Result<Void> saveGoal(@Valid @RequestBody VaultGoalSaveRequest request) {
        vaultService.setGoal(request.getGoalAmount());
        return Result.success();
    }

    @PostMapping("/transfer-surplus")
    public Result<VaultTransferVO> transferSurplus(@RequestBody(required = false) VaultTransferRequest request) {
        return Result.success(vaultService.transferSurplus(
                request == null ? null : request.getMonth(),
                request == null ? null : request.getGoalId()));
    }
}
