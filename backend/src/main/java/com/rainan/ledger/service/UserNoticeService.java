package com.rainan.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.UserContext;
import com.rainan.ledger.entity.SysUser;
import com.rainan.ledger.entity.SysUserNotice;
import com.rainan.ledger.mapper.SysUserMapper;
import com.rainan.ledger.mapper.SysUserNoticeMapper;
import com.rainan.ledger.vo.UserNoticeVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserNoticeService {

    private final SysUserMapper userMapper;
    private final SysUserNoticeMapper noticeMapper;

    @Transactional
    public void sendNotice(Long userId, String rawContent) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        String content = rawContent == null ? "" : rawContent.trim();
        if (content.isEmpty()) {
            throw new BusinessException(400, "通知内容不能为空");
        }

        SysUserNotice notice = new SysUserNotice();
        notice.setUserId(userId);
        notice.setContent(content);
        notice.setIsRead(0);
        notice.setCreatedAt(LocalDateTime.now());
        noticeMapper.insert(notice);
    }

    public List<UserNoticeVO> listUnreadNotices() {
        Long userId = UserContext.requireCurrentUserId();
        List<SysUserNotice> list = noticeMapper.selectList(Wrappers.<SysUserNotice>lambdaQuery()
                .eq(SysUserNotice::getUserId, userId)
                .eq(SysUserNotice::getIsRead, 0)
                .orderByAsc(SysUserNotice::getId));
        return list.stream()
                .map(n -> new UserNoticeVO(n.getId(), n.getContent(), n.getIsRead(), n.getCreatedAt()))
                .toList();
    }

    public List<UserNoticeVO> listAllNotices() {
        Long userId = UserContext.requireCurrentUserId();
        List<SysUserNotice> list = noticeMapper.selectList(Wrappers.<SysUserNotice>lambdaQuery()
                .eq(SysUserNotice::getUserId, userId)
                .orderByDesc(SysUserNotice::getId));
        return list.stream()
                .map(n -> new UserNoticeVO(n.getId(), n.getContent(), n.getIsRead(), n.getCreatedAt()))
                .toList();
    }

    @Transactional
    public void ackUnreadNotices() {
        Long userId = UserContext.requireCurrentUserId();
        noticeMapper.update(null, Wrappers.<SysUserNotice>lambdaUpdate()
                .eq(SysUserNotice::getUserId, userId)
                .eq(SysUserNotice::getIsRead, 0)
                .set(SysUserNotice::getIsRead, 1));
    }

    @Transactional
    public void deleteNotice(Long noticeId) {
        Long userId = UserContext.requireCurrentUserId();
        noticeMapper.delete(Wrappers.<SysUserNotice>lambdaQuery()
                .eq(SysUserNotice::getId, noticeId)
                .eq(SysUserNotice::getUserId, userId));
    }
}
