package com.fincore.config;

import com.fincore.security.LoginRateLimitInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Spring MVC configuration registering HTTP request interceptors for sensitive routes.
 *
 * <p><b>Previous Flow:</b> Loaded during Spring Boot startup from {@code FincoreApplication},
 * receiving {@link LoginRateLimitInterceptor}.
 *
 * <p><b>Current Responsibility:</b> Implements {@link WebMvcConfigurer} to attach
 * {@link LoginRateLimitInterceptor} exclusively to auth, registration, profile contact-change,
 * and OTP endpoints so normal banking reads/transfers aren't unnecessarily rate-limited.
 *
 * <p><b>Next Flow:</b> Spring MVC's {@code DispatcherServlet} executes
 * {@link LoginRateLimitInterceptor#preHandle} before matching controllers run.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final LoginRateLimitInterceptor loginRateLimitInterceptor;

    public WebConfig(LoginRateLimitInterceptor loginRateLimitInterceptor) {
        this.loginRateLimitInterceptor = loginRateLimitInterceptor;
    }

    // Applies per-IP rate limiting to authentication, registration, profile contact, and OTP paths.
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(loginRateLimitInterceptor)
                .addPathPatterns(
                        "/api/auth/login",
                        "/api/auth/login/otp/**",
                        "/api/auth/refresh",
                        "/api/auth/verify-registration",
                        "/api/auth/resend-verification",
                        "/api/auth/forgot-password",
                        "/api/auth/reset-password",
                        "/api/customers/register",
                        "/api/customers/profile/email/**",
                        "/api/customers/profile/mobile/**",
                        "/api/otp/**"
                );
    }
}
