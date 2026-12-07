package com.rainan.ledger.service;

import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.support.ServiceTestSupport;
import com.rainan.ledger.vo.LoginVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuthServiceTest extends ServiceTestSupport {

    @Test
    @DisplayName("用户名重复注册返回 400")
    void duplicateUsernameIsRejected() {
        String username = randomUsername();
        registerUser(username);

        expectError(400, () -> authService.register(registerRequest(username)));
    }

    @Test
    @DisplayName("登录账号大小写不敏感")
    void loginIgnoresUsernameCase() {
        String username = randomUsername().toUpperCase();
        Long userId = registerUser(username);

        LoginVO login = authService.login(loginRequest(username.toLowerCase()));

        assertEquals(userId, login.getUserId());
    }

    @Test
    @DisplayName("仅大小写不同的重名注册返回 400")
    void duplicateUsernameIgnoresCase() {
        String username = randomUsername();
        registerUser(username);

        expectError(400, () -> authService.register(registerRequest(username.toUpperCase())));
    }

    @Test
    @DisplayName("账号被禁用后登录返回 403")
    void disabledAccountCannotLogin() {
        String username = randomUsername();
        Long userId = registerUser(username);

        SysUser patch = new SysUser();
        patch.setId(userId);
        patch.setStatus(0);
        userMapper.updateById(patch);

        expectError(403, () -> authService.login(loginRequest(username)));
    }

    @Test
    @DisplayName("退出登录令 token_version +1，旧 token 版本仍是 0")
    void logoutInvalidatesIssuedToken() {
        String username = randomUsername();
        Long userId = registerUser(username);
        LoginVO login = authService.login(loginRequest(username));

        loginAs(userId);
        authService.logout();

        SysUser reloaded = userMapper.selectById(userId);
        assertEquals(Integer.valueOf(1), reloaded.getTokenVersion());
        assertEquals(0, jwtUtil.parse(login.getToken()).tokenVersion());
    }
}
