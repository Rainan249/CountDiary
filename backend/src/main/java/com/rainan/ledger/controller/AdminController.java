package com.rainan.ledger.controller;

import com.rainan.ledger.common.RequireAdmin;
import com.rainan.ledger.common.Result;
import com.rainan.ledger.dto.AdminDefaultAiConfigSaveRequest;
import com.rainan.ledger.dto.AdminUserCreateRequest;
import com.rainan.ledger.dto.AdminUserNoticeRequest;
import com.rainan.ledger.dto.AdminUserQueryRequest;
import com.rainan.ledger.dto.AdminUserStatusRequest;
import com.rainan.ledger.dto.AdminUserUpdateRequest;
import com.rainan.ledger.dto.CategorySaveRequest;
import com.rainan.ledger.dto.ModelListRequest;
import com.rainan.ledger.service.AdminService;
import com.rainan.ledger.service.AiConfigService;
import com.rainan.ledger.service.CategoryService;
import com.rainan.ledger.service.UserNoticeService;
import com.rainan.ledger.vo.AdminDefaultAiConfigVO;
import com.rainan.ledger.vo.AdminOverviewVO;
import com.rainan.ledger.vo.AdminUserVO;
import com.rainan.ledger.vo.CategoryVO;
import com.rainan.ledger.vo.IdVO;
import com.rainan.ledger.vo.PageVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@RequireAdmin
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;
    private final AiConfigService aiConfigService;
    private final UserNoticeService userNoticeService;
    private final CategoryService categoryService;

    @GetMapping("/overview")
    public Result<AdminOverviewVO> overview() {
        return Result.success(adminService.overview());
    }

    @GetMapping("/users")
    public Result<PageVO<AdminUserVO>> users(AdminUserQueryRequest query) {
        return Result.success(adminService.listUsers(query));
    }

    @PostMapping("/users")
    public Result<IdVO> createUser(@Valid @RequestBody AdminUserCreateRequest request) {
        return Result.success(new IdVO(adminService.createUser(request)));
    }

    @PutMapping("/users/{id}")
    public Result<Void> updateUser(@PathVariable Long id, @Valid @RequestBody AdminUserUpdateRequest request) {
        adminService.updateUser(id, request);
        return Result.success();
    }

    @DeleteMapping("/users/{id}")
    public Result<Void> deleteUser(@PathVariable Long id) {
        adminService.deleteUser(id);
        return Result.success();
    }

    @PatchMapping("/users/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody AdminUserStatusRequest request) {
        adminService.updateStatus(id, request.getStatus());
        return Result.success();
    }

    @PostMapping("/users/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long id) {
        adminService.resetPassword(id);
        return Result.success();
    }

    @PostMapping("/users/{id}/notice")
    public Result<Void> sendNotice(@PathVariable Long id, @Valid @RequestBody AdminUserNoticeRequest request) {
        userNoticeService.sendNotice(id, request.getContent());
        return Result.success();
    }

    @GetMapping("/ai-default")
    public Result<AdminDefaultAiConfigVO> getDefaultAiConfig() {
        return Result.success(aiConfigService.getAdminDefaultConfig());
    }

    @PutMapping("/ai-default")
    public Result<Void> saveDefaultAiConfig(@Valid @RequestBody AdminDefaultAiConfigSaveRequest request) {
        aiConfigService.saveAdminDefaultConfig(request);
        return Result.success();
    }

    @PostMapping("/ai-default/models")
    public Result<List<String>> fetchDefaultAiModels(@Valid @RequestBody ModelListRequest request) {
        return Result.success(aiConfigService.fetchAdminDefaultModels(request));
    }

    @GetMapping("/categories")
    public Result<List<CategoryVO>> listSystemCategories(
            @RequestParam(value = "type", required = false) Integer type) {
        return Result.success(categoryService.listSystem(type));
    }

    @PostMapping("/categories")
    public Result<IdVO> createSystemCategory(@Valid @RequestBody CategorySaveRequest request) {
        return Result.success(new IdVO(categoryService.createSystem(request)));
    }

    @PutMapping("/categories/{id}")
    public Result<Void> updateSystemCategory(
            @PathVariable Long id,
            @Valid @RequestBody CategorySaveRequest request) {
        categoryService.updateSystem(id, request);
        return Result.success();
    }

    @DeleteMapping("/categories/{id}")
    public Result<Void> deleteSystemCategory(@PathVariable Long id) {
        categoryService.deleteSystem(id);
        return Result.success();
    }
}
