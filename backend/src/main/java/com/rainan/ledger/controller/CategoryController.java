package com.rainan.ledger.controller;

import com.rainan.ledger.common.Result;
import com.rainan.ledger.service.CategoryService;
import com.rainan.ledger.vo.CategoryVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @GetMapping
    public Result<List<CategoryVO>> list(@RequestParam(value = "type", required = false) Integer type) {
        return Result.success(categoryService.list(type));
    }
}
