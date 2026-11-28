package com.example.notehelper.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

@Configuration
public class CorsConfig {

    @Bean
    public CorsFilter corsFilter() {
        CorsConfiguration config = new CorsConfiguration();
        // ✅ 允许所有域名（开发环境）
        config.addAllowedOriginPattern("*");
        // ✅ 允许所有请求头
        config.addAllowedHeader("*");
        // ✅ 允许所有请求方法（包括 OPTIONS）
        config.addAllowedMethod("*");
        // ✅ 允许携带凭证（Cookie/Token）
        config.setAllowCredentials(true);
        // ✅ 预检请求缓存时间（秒）
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return new CorsFilter(source);
    }
}