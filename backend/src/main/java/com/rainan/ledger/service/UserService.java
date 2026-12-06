package com.rainan.ledger.service;

import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.dto.UpdatePasswordRequest;
import com.rainan.ledger.dto.UpdateProfileRequest;
import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.mapper.SysUserMapper;
import com.rainan.ledger.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserService {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public UserVO getCurrentUser() {
        return UserVO.from(requireCurrentUser());
    }

    public void updatePassword(UpdatePasswordRequest request) {
        SysUser user = requireCurrentUser();
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw new BusinessException(400, "原密码不正确");
        }
        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new BusinessException(400, "新密码不能与原密码相同");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        int tokenVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        user.setTokenVersion(tokenVersion + 1);
        userMapper.updateById(user);
    }

    public UserVO updateProfile(UpdateProfileRequest request) {
        SysUser user = requireCurrentUser();
        user.setNickname(request.getNickname().trim());
        userMapper.updateById(user);
        return UserVO.from(user);
    }

    private SysUser requireCurrentUser() {
        SysUser user = userMapper.selectById(UserContext.requireCurrentUserId());
        if (user == null) {
            throw new BusinessException(401, "登录状态已失效，请重新登录");
        }
        return user;
    }
}
