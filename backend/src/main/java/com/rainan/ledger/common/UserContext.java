package com.rainan.ledger.common;

/**
 * 当前登录用户上下文：AuthInterceptor 校验用户状态后写入 userId 与 role，请求结束清理。
 * 业务层与 Spring AI Tool 只能通过这里获取 userId，禁止信任前端入参。
 */
public final class UserContext {

    private static final ThreadLocal<Long> CURRENT_USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<Integer> CURRENT_ROLE = new ThreadLocal<>();

    private UserContext() {
    }

    public static void setCurrentUser(Long userId, Integer role) {
        CURRENT_USER_ID.set(userId);
        CURRENT_ROLE.set(role);
    }

    public static Long getCurrentUserId() {
        return CURRENT_USER_ID.get();
    }

    public static Integer getCurrentRole() {
        return CURRENT_ROLE.get();
    }

    public static Long requireCurrentUserId() {
        Long userId = CURRENT_USER_ID.get();
        if (userId == null) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
        return userId;
    }

    public static void clear() {
        CURRENT_USER_ID.remove();
        CURRENT_ROLE.remove();
    }
}
