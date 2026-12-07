package com.rainan.ledger.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.filter.CharacterEncodingFilter;

/**
 * Servlet 过滤器注册：显式声明 UTF-8 编码过滤器，保证请求参数与响应正文统一按 UTF-8 编解码。
 */
@Configuration
public class WebFilterConfig {

    /**
     * 显式编码器：以同名 Bean 顶替 Spring Boot 的默认编码配置，强制请求与响应均使用 UTF-8。
     */
    @Bean
    public CharacterEncodingFilter characterEncodingFilter() {
        CharacterEncodingFilter filter = new CharacterEncodingFilter();
        filter.setEncoding("UTF-8");
        filter.setForceEncoding(true);
        return filter;
    }

    /**
     * 过滤器注册：对所有 URL 生效，并置于过滤器链最前端，早于拦截器与业务逻辑执行。
     */
    @Bean
    public FilterRegistrationBean<CharacterEncodingFilter> characterEncodingFilterRegistration(
            CharacterEncodingFilter characterEncodingFilter) {
        FilterRegistrationBean<CharacterEncodingFilter> registration =
                new FilterRegistrationBean<>(characterEncodingFilter);
        registration.addUrlPatterns("/*");
        registration.setName("characterEncodingFilter");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
