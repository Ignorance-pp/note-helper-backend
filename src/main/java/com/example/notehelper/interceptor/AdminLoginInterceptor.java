package com.example.notehelper.interceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AdminLoginInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String uri = request.getRequestURI();

        // 登录页面和静态资源放行
        if (uri.equals("/admin/login") ||
                uri.equals("/admin/login/do") ||
                uri.startsWith("/admin/css") ||
                uri.startsWith("/admin/js") ||
                uri.startsWith("/admin/images") ||
                uri.startsWith("/favicon.ico")) {
            return true;
        }

        // 检查是否已登录
        HttpSession session = request.getSession();
        Object adminUser = session.getAttribute("adminUser");
        if (adminUser == null) {
            response.sendRedirect("/admin/login");
            return false;
        }

        return true;
    }
}