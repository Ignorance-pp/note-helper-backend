package com.example.notehelper.interceptor;

import com.example.notehelper.common.BusinessException;
import com.example.notehelper.common.ResultCode;
import com.example.notehelper.entity.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AdminInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 放行 OPTIONS 预检请求
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String uri = request.getRequestURI();
        System.out.println("=== AdminInterceptor 拦截请求 ===");
        System.out.println("请求路径: " + uri);

        // 从 Session 获取管理员信息
        HttpSession session = request.getSession();
        User adminUser = (User) session.getAttribute("adminUser");

        if (adminUser == null) {
            System.out.println("❌ Session 中没有 adminUser，未登录");
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        if (adminUser.getRole() == null || adminUser.getRole() != 1) {
            System.out.println("❌ 用户不是管理员");
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        // 将用户信息存入 request 供后续使用
        request.setAttribute("userId", adminUser.getId());
        request.setAttribute("userRole", adminUser.getRole());

        System.out.println("✅ 管理员验证成功, userId: " + adminUser.getId());
        return true;
    }
}