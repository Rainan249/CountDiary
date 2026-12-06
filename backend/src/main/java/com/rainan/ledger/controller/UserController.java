package com.rainan.ledger.controller;

import com.rainan.ledger.common.Result;
import com.rainan.ledger.dto.UpdatePasswordRequest;
import com.rainan.ledger.dto.UpdateProfileRequest;
import com.rainan.ledger.service.AchievementService;
import com.rainan.ledger.service.UserService;
import com.rainan.ledger.vo.UserAchievementVO;
import com.rainan.ledger.vo.UserVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final AchievementService achievementService;

    @GetMapping("/me")
    public Result<UserVO> me() {
        return Result.success(userService.getCurrentUser());
    }

    @GetMapping("/achievements")
    public Result<UserAchievementVO> achievements() {
        return Result.success(achievementService.getUserAchievements());
    }

    @PutMapping("/password")
    public Result<Void> updatePassword(@Valid @RequestBody UpdatePasswordRequest request) {
        userService.updatePassword(request);
        return Result.success();
    }

    @PutMapping("/profile")
    public Result<UserVO> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return Result.success(userService.updateProfile(request));
    }
}
