package com.practice.springbootserver.config;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import com.practice.springbootserver.service.FileStorageService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final FileStorageService fileStorageService;

    public WebMvcConfig(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    /**
     * 全局登录校验：除免登录接口（含后台 /admin/auth 与 App /app/auth 的登录、注册、扫码取码/轮询、App 无感刷新）、
     * 错误页、健康检查与已上传文件访问外，其余接口均需携带有效 token
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> {
                    // CORS 预检请求（OPTIONS）不校验登录
                    if ("OPTIONS".equalsIgnoreCase(SaHolder.getRequest().getMethod())) {
                        return;
                    }
                    StpUtil.checkLogin();
                }))
                .addPathPatterns("/**")
                .excludePathPatterns(
                        // 后台管理端免登录接口
                        "/admin/auth/login", "/admin/auth/register", "/admin/auth/qr/create", "/admin/auth/qr/status",
                        // App 端免登录接口
                        "/app/auth/login", "/app/auth/refresh", "/app/auth/register",
                        "/ws", "/error", "/favicon.ico", "/actuator/**", fileStorageService.urlPrefix() + "/**");
    }

    /**
     * 上传文件静态访问映射：/uploads/** -> 本地上传目录（头像等图片可直接通过 URL 访问）
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler(fileStorageService.urlPrefix() + "/**")
                .addResourceLocations(fileStorageService.rootUri());
    }

    /**
     * 前后端分离跨域配置：用 Filter 处理，保证预检请求在进入拦截器前即可返回。
     * 使用 Authorization 请求头传递 token，不依赖 Cookie，因此不开启 allowCredentials。
     */
    @Bean
    public CorsFilter corsFilter() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("*"));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return new CorsFilter(source);
    }
}
