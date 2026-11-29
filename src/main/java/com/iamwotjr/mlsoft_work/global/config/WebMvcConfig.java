package com.iamwotjr.mlsoft_work.global.config;

import com.iamwotjr.mlsoft_work.global.auth.AdminAuthInterceptor;
import com.iamwotjr.mlsoft_work.global.auth.CurrentMemberIdArgumentResolver;
import com.iamwotjr.mlsoft_work.global.auth.DeviceHmacInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final DeviceHmacInterceptor deviceHmacInterceptor;
    private final AdminAuthInterceptor adminAuthInterceptor;
    private final CurrentMemberIdArgumentResolver currentMemberIdArgumentResolver;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(deviceHmacInterceptor)
                .addPathPatterns("/api/devices/status");

        registry.addInterceptor(adminAuthInterceptor)
                .addPathPatterns(
                        "/api/devices/unreported",
                        "/api/devices/*/block",
                        "/api/devices/*/unblock"
                );
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(currentMemberIdArgumentResolver);
    }
}
