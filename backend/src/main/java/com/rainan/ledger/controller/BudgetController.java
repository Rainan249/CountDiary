package com.rainan.ledger.controller;

import com.rainan.ledger.common.Result;
import com.rainan.ledger.dto.BudgetSaveRequest;
import com.rainan.ledger.service.BudgetService;
import com.rainan.ledger.vo.BudgetVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/budgets")
@RequiredArgsConstructor
public class BudgetController {

    private final BudgetService budgetService;

    @GetMapping
    public Result<BudgetVO> overview(@RequestParam String month) {
        return Result.success(budgetService.getOverview(month));
    }

    @PostMapping
    public Result<Void> save(@Valid @RequestBody BudgetSaveRequest request) {
        budgetService.save(request);
        return Result.success();
    }
}
