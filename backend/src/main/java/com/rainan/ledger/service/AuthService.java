package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.JwtUtil;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.LoginRequest;
import com.rainan.ledger.dto.RegisterRequest;
import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.mapper.SysUserMapper;
import com.rainan.ledger.vo.LoginVO;
import com.rainan.ledger.vo.RegisterVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final UserActivityService userActivityService;
    private final VaultService vaultService;

    @Transactional
    public RegisterVO register(RegisterRequest request) {
        Long existing = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .apply("LOWER(username) = LOWER({0})", request.getUsername()));
        if (existing > 0) {
            throw new BusinessException(400, "用户名已存在");
        }

        SysUser user = new SysUser();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setNickname(request.getNickname());
        user.setRole(0);
        user.setStatus(1);
        user.setActiveDays(0);
        user.setStreakDays(0);
        user.setTokenVersion(0);
        try {
            userMapper.insert(user);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(400, "用户名已存在");
        }
        vaultService.ensureDefaultGoal(user.getId());

        return new RegisterVO(user.getId());
    }

    public LoginVO login(LoginRequest request) {
        List<SysUser> matches = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                .apply("LOWER(username) = LOWER({0})", request.getUsername()));
        SysUser user = matches.stream()
                .filter(candidate -> candidate.getUsername().equals(request.getUsername()))
                .findFirst()
                .orElse(matches.isEmpty() ? null : matches.get(0));
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BusinessException(401, "用户名或密码错误");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new BusinessException(403, "该账号已被管理员禁用");
        }

        userActivityService.touch(user.getId());
        int tokenVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), tokenVersion);
        Integer role = user.getRole() == null ? 0 : user.getRole();
        boolean isDefaultPassword = "123456".equals(request.getPassword());
        return new LoginVO(token, user.getId(), user.getUsername(), user.getNickname(), role, isDefaultPassword);
    }

    /**
     * 退出登录：令牌版本 +1，使该用户此前签发的全部 token 立即失效。
     */
    public void logout() {
        Long userId = UserContext.requireCurrentUserId();
        int updated = userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
                .eq(SysUser::getId, userId)
                .setSql("token_version = COALESCE(token_version, 0) + 1")
                .set(SysUser::getUpdatedAt, LocalDateTime.now()));
        if (updated == 0) {
            throw new BusinessException(401, "登录状态已失效，请重新登录");
        }
    }
}
