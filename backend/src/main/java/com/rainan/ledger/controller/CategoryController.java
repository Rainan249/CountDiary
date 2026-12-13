package com.rainan.ledger.controller;

import com.rainan.ledger.common.Result;
import com.rainan.ledger.dto.CategorySaveRequest;
import com.rainan.ledger.service.CategoryService;
import com.rainan.ledger.vo.CategoryVO;
import com.rainan.ledger.vo.IdVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

    @PostMapping
    public Result<IdVO> create(@Valid @RequestBody CategorySaveRequest request) {
        return Result.success(new IdVO(categoryService.createCustom(request)));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody CategorySaveRequest request) {
        categoryService.updateCustom(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        categoryService.deleteCustom(id);
        return Result.success();
    }
}
