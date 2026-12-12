package com.rainan.ledger.controller;

import com.rainan.ledger.common.Result;
import com.rainan.ledger.dto.UpdatePasswordRequest;
import com.rainan.ledger.dto.UpdateProfileRequest;
import com.rainan.ledger.service.AchievementService;
import com.rainan.ledger.service.UserNoticeService;
import com.rainan.ledger.service.UserService;
import com.rainan.ledger.vo.UserAchievementVO;
import com.rainan.ledger.vo.UserNoticeVO;
import com.rainan.ledger.vo.UserVO;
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

@RestController
@RequestMapping("/api/v1/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final AchievementService achievementService;
    private final UserNoticeService userNoticeService;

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

    @GetMapping("/notices")
    public Result<java.util.List<UserNoticeVO>> allNotices() {
        return Result.success(userNoticeService.listAllNotices());
    }

    @GetMapping("/notices/unread")
    public Result<java.util.List<UserNoticeVO>> unreadNotices() {
        return Result.success(userNoticeService.listUnreadNotices());
    }

    @PostMapping("/notices/ack")
    public Result<Void> ackNotices() {
        userNoticeService.ackUnreadNotices();
        return Result.success();
    }

    @DeleteMapping("/notices/{id}")
    public Result<Void> deleteNotice(@PathVariable Long id) {
        userNoticeService.deleteNotice(id);
        return Result.success();
    }
}
