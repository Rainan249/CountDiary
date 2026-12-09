package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用户活跃度统计：登录成功与新增账单时刷新。
 * 同一自然日内只记一次活跃；连续记账天数按“昨天有活跃”累加，否则重置为 1。
 */
@Service
@RequiredArgsConstructor
public class UserActivityService {

    private final SysUserMapper userMapper;

    public void touch(Long userId) {
        if (userId == null) {
            return;
        }
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        LocalDateTime lastActiveAt = user.getLastActiveAt();
        int activeDays = user.getActiveDays() == null ? 0 : user.getActiveDays();
        int streakDays = user.getStreakDays() == null ? 0 : user.getStreakDays();

        if (lastActiveAt == null) {
            activeDays += 1;
            streakDays = 1;
        } else {
            LocalDate lastDate = lastActiveAt.toLocalDate();
            if (lastDate.isBefore(today)) {
                activeDays += 1;
                streakDays = lastDate.plusDays(1).equals(today) ? streakDays + 1 : 1;
            } else if (streakDays <= 0) {
                streakDays = 1;
            }
        }

        userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, userId)
                .set(SysUser::getLastActiveAt, now)
                .set(SysUser::getActiveDays, activeDays)
                .set(SysUser::getStreakDays, streakDays)
                .set(SysUser::getUpdatedAt, now));
    }
}
