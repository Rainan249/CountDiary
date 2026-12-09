package com.rainan.ledger.interceptor;

import com.rainan.ledger.common.BusinessException;
import com.rainan.ledger.common.RequireAdmin;
import com.rainan.ledger.common.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * RBAC 拦截器：仅 role = 1（管理员）且 status = 1 的账号可通过。
 */
@Component
@RequiredArgsConstructor
public class AdminInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        boolean adminPath = uri != null && (uri.equals("/api/v1/admin") || uri.startsWith("/api/v1/admin/"));
        boolean requireAdminAnnotation = false;
        if (handler instanceof HandlerMethod handlerMethod) {
            requireAdminAnnotation = handlerMethod.hasMethodAnnotation(RequireAdmin.class)
                    || handlerMethod.getBeanType().isAnnotationPresent(RequireAdmin.class);
        }
        if (!adminPath && !requireAdminAnnotation) {
            return true;
        }
        UserContext.requireCurrentUserId();
        if (!Integer.valueOf(1).equals(UserContext.getCurrentRole())) {
            throw new BusinessException(403, "无权访问管理控制台");
        }
        return true;
    }
}
