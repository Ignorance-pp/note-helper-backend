package com.example.notehelper.interceptor;

import com.example.notehelper.common.BusinessException;
import com.example.notehelper.common.ResultCode;
import com.example.notehelper.common.UserContext;
import com.example.notehelper.entity.LoginLog;
import com.example.notehelper.entity.User;
import com.example.notehelper.mapper.LoginLogMapper;
import com.example.notehelper.mapper.UserMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.LocalDateTime;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    @Autowired
    private LoginLogMapper loginLogMapper;

    @Autowired
    private UserMapper userMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 放行 OPTIONS 预检请求
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String uri = request.getRequestURI();
        System.out.println("=== AuthInterceptor 拦截请求 ===");
        System.out.println("请求路径: " + uri);

        // ✅ 检查是否应该被排除（双重保险）
        if (shouldExclude(uri)) {
            System.out.println("⚠️ 请求被排除，跳过认证");
            return true;
        }

        String token = request.getHeader("Authorization");
        if (token == null || token.isEmpty()) {
            System.out.println("❌ 没有 Token");
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        if (token.startsWith("Bearer ")) {
            token = token.substring(7);
        }

        System.out.println("🔐 验证Token: " + token);

        LoginLog loginLog = loginLogMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<LoginLog>()
                        .eq("token", token)
                        .gt("expire_time", LocalDateTime.now())
        );

        if (loginLog == null) {
            System.out.println("❌ Token无效或已过期");
            throw new BusinessException(ResultCode.TOKEN_INVALID);
        }

        User user = userMapper.selectById(loginLog.getUserId());
        if (user == null) {
            System.out.println("❌ 用户不存在");
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }

        if (user.getStatus() != 1) {
            System.out.println("❌ 用户已被禁用");
            throw new BusinessException(400, "账号已被禁用");
        }

        UserContext.setUserId(user.getId());
        UserContext.setUserRole(user.getRole());

        request.setAttribute("userId", user.getId());
        request.setAttribute("userRole", user.getRole());

        System.out.println("✅ Token验证成功, userId: " + user.getId());
        System.out.println("=== AuthInterceptor 处理完成 ===\n");

        return true;
    }

    /**
     * ✅ 判断请求是否应该被排除
     */
    private boolean shouldExclude(String uri) {
        // ===== 1. 用户端登录注册 (✅ 补齐了 wxlogin 和 captcha) =====
        if (uri.equals("/user/login") ||
                uri.equals("/user/register") ||
                uri.equals("/user/wxlogin") ||
                uri.equals("/user/captcha")) {
            return true;
        }

        // ===== 2. 测试接口 =====
        if (uri.equals("/hello")) {
            return true;
        }

        // ===== 3. 后台登录 =====
        if (uri.equals("/admin/login") || uri.equals("/admin/login/do")) {
            return true;
        }

        // ===== 4. ✅ 后台静态资源 =====
        if (uri.startsWith("/admin/") && !uri.startsWith("/admin/api/")) {
            return true;
        }

        // ===== 5. ✅ favicon =====
        if (uri.equals("/favicon.ico")) {
            return true;
        }

        // ===== 6. ✅ 社区接口无需登录即可浏览 =====
        if (uri.startsWith("/share/community")) {
            return true;
        }

        // ===== 7. ✅ 查看分享 =====
        if (uri.startsWith("/share/") &&
                !uri.equals("/share/my-list") &&
                !uri.equals("/share/create") &&
                !uri.equals("/share/update-permission")) {
            return true;
        }

        // ===== 8. 放行上传的静态图片 =====
        if (uri.startsWith("/uploads/")) {
            return true;
        }

        return false;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) throws Exception {
        UserContext.clear();
        System.out.println("🧹 请求结束，ThreadLocal 已清除\n");
    }
}