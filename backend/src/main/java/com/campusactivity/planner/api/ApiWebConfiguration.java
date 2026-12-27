package com.campusactivity.planner.api;

import com.campusactivity.planner.account.AccountSession;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Set;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class ApiWebConfiguration implements WebMvcConfigurer {
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "DELETE");
    private final AccountSession sessions;

    ApiWebConfiguration(AccountSession sessions) {
        this.sessions = sessions;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (handler instanceof HandlerMethod method) {
                    boolean requiresLogin = !method.hasMethodAnnotation(PublicApi.class);
                    String requiredRole = method.hasMethodAnnotation(AdminApi.class) ? "ADMIN" : null;
                    Long userId = sessions.verify(request, requiresLogin,
                            WRITE_METHODS.contains(request.getMethod()), requiredRole);
                    request.setAttribute(ApiRequest.USER_ID_ATTRIBUTE, userId);
                }
                return true;
            }
        }).addPathPatterns("/api", "/api/**");
    }

    @Bean
    FilterRegistrationBean<Filter> apiCacheControl() {
        Filter filter = (request, response, chain) -> {
            ((HttpServletResponse) response).setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            chain.doFilter(request, response);
        };
        var registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns("/api/*");
        return registration;
    }
}
