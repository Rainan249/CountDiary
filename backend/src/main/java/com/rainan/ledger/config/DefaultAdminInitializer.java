package com.rainan.ledger.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 默认管理员账号：admin / 123456。
 * 仅在账号不存在时创建；已存在时只补齐 ADMIN 角色，不覆盖用户改过的密码。
 */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class DefaultAdminInitializer implements ApplicationRunner {

    private static final String DEFAULT_USERNAME = "admin";
    private static final String DEFAULT_PASSWORD = "123456";

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(ApplicationArguments args) {
        SysUser admin = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .apply("LOWER(username) = LOWER({0})", DEFAULT_USERNAME)
                .last("LIMIT 1"));
        if (admin == null) {
            SysUser user = new SysUser();
            user.setUsername(DEFAULT_USERNAME);
            user.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
            user.setNickname("系统管理员");
            user.setRole(1);
            user.setStatus(1);
            user.setActiveDays(0);
            user.setStreakDays(0);
            user.setTokenVersion(0);
            user.setVaultGoal(new BigDecimal("1000.00"));
            userMapper.insert(user);
            log.info("Created default admin account '{}'", DEFAULT_USERNAME);
            return;
        }
        if (!Integer.valueOf(1).equals(admin.getRole())) {
            userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                    .eq(SysUser::getId, admin.getId())
                    .set(SysUser::getRole, 1)
                    .set(SysUser::getUpdatedAt, LocalDateTime.now()));
            log.info("Promoted existing account '{}' to ADMIN", admin.getUsername());
        }
    }
}
