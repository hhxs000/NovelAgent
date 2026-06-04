package com.hhxs.novelagent.modules.login.interceptor;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 用户上下文拦截器
 * 在请求处理前，从 Sa-Token 获取用户ID并设置到请求属性中
 * 注意：由于 ScopedValue 的特性，这里使用请求属性存储，由 Controller 层负责设置到 ScopedValue
 */
@Component
public class UserContextInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 检查是否已登录
        if (StpUtil.isLogin()) {
            Long userId = StpUtil.getLoginIdAsLong();
            // 将用户ID设置到请求属性中，供后续使用
            request.setAttribute("currentUserId", userId);
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 清理请求属性
        request.removeAttribute("currentUserId");
    }
}
