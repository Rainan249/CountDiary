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
                .eq(SysUser::getUsername, DEFAULT_USERNAME));
        if (admin == null) {
            SysUser user = new SysUser();
            user.setUsername(DEFAULT_USERNAME);
            user.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
            user.setNickname("系统管理员");
            user.setRole("ADMIN");
            user.setStatus(1);
            user.setActiveDays(0);
            user.setStreakDays(0);
            user.setVaultGoal(new BigDecimal("1000.00"));
            userMapper.insert(user);
            log.info("Created default admin account '{}'", DEFAULT_USERNAME);
            return;
        }
        if (!"ADMIN".equalsIgnoreCase(admin.getRole())) {
            userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                    .eq(SysUser::getId, admin.getId())
                    .set(SysUser::getRole, "ADMIN"));
            log.info("Promoted existing account '{}' to ADMIN", DEFAULT_USERNAME);
        }
    }
}
