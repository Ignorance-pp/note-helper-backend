package com.example.notehelper.config;

import com.example.notehelper.interceptor.AdminInterceptor;
import com.example.notehelper.interceptor.AuthInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Autowired
    private AuthInterceptor authInterceptor;

    @Autowired
    private AdminInterceptor adminInterceptor;

    // ✅ 新增：静态资源映射 (让浏览器能访问 uploads 文件夹里的图片)
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations("file:" + System.getProperty("user.dir") + "/uploads/");
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // ✅ 认证拦截器（管理小程序端 Token 认证）
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        // ===== 用户端登录注册 =====
                        "/user/login",
                        "/user/register",
                        "/user/wxlogin", // ✅ 新增：放行微信登录
                        "/hello",

                        // ===== 后台登录 =====
                        "/admin/login",
                        "/admin/login/do",

                        // ===== ✅ 后台所有静态资源 =====
                        "/admin/*.html",
                        "/admin/**/*.html",
                        "/admin/*.css",
                        "/admin/**/*.css",
                        "/admin/*.js",
                        "/admin/**/*.js",
                        "/admin/*.png",
                        "/admin/**/*.png",
                        "/admin/*.jpg",
                        "/admin/**/*.jpg",
                        "/admin/*.jpeg",
                        "/admin/**/*.jpeg",
                        "/admin/*.gif",
                        "/admin/**/*.gif",
                        "/admin/*.svg",
                        "/admin/**/*.svg",
                        "/admin/*.ico",
                        "/admin/**/*.ico",
                        "/admin/*.woff",
                        "/admin/**/*.woff",
                        "/admin/*.woff2",
                        "/admin/**/*.woff2",
                        "/admin/*.ttf",
                        "/admin/**/*.ttf",

                        // ===== ✅ 后台 API（交给 AdminInterceptor 单独管理）=====
                        "/admin/api/**",

                        // ===== ✅ favicon =====
                        "/favicon.ico",

                        // ===== 分享查看（不需要登录）=====
                        "/share/{code}",

                        // ✅ 关键：放行上传图片的访问路径
                        "/uploads/**"
                )
                .order(1);

        // ✅ 管理员权限拦截器（只管 /admin/api/**）
        registry.addInterceptor(adminInterceptor)
                .addPathPatterns("/admin/api/**")
                .excludePathPatterns(
                        "/admin/login",
                        "/admin/login/do"
                )
                .order(2);
    }
}