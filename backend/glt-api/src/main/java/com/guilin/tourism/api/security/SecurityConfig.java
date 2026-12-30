package com.guilin.tourism.api.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.common.api.ResultCode;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Spring Security 配置。
 *
 * <p>无状态 JWT 认证 + 方法级权限注解：</p>
 * <ul>
 *   <li>登录、硬件上报、小程序浏览类接口免登录；</li>
 *   <li>管理端接口要求登录，细粒度权限用控制器上的 {@code @PreAuthorize} 控制；</li>
 *   <li>数据范围（全平台 / 本景区 / 本店铺）在 {@link SecurityUtils} 里统一收口。</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final ObjectMapper objectMapper;

    public SecurityConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthenticationFilter jwtFilter) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
            .authorizeHttpRequests(auth -> auth
                // SSE / 异步请求要放行 ASYNC 与 ERROR 派发：
                // Spring Security 6 默认会过滤异步派发，而异步线程上没有 SecurityContext，
                // 会被判成 Access Denied，导致流式接口（/agent/chat/stream）中断。
                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ASYNC,
                        jakarta.servlet.DispatcherType.ERROR).permitAll()
                // 登录接口开放
                .requestMatchers("/api/v1/auth/login").permitAll()
                // 硬件设备上报：真实环境应校验设备密钥，这里占位开放
                .requestMatchers("/api/v1/traffic/collect").permitAll()
                // 小程序游客端接口：接入微信登录前先放开匿名访问
                .requestMatchers("/api/v1/mini/**").permitAll()
                // 小程序端浏览类接口免登录（未登录也能看景点、资讯、商品）
                .requestMatchers(HttpMethod.GET,
                        "/api/v1/scenic/**", "/api/v1/content/**", "/api/v1/trade/products/**",
                        "/api/v1/trade/orders/mine", "/api/v1/user/**",
                        "/api/v1/profile/**", "/api/v1/route/**").permitAll()
                // 小程序游客下单链路：接入微信登录后应改为需要登录
                .requestMatchers(HttpMethod.POST,
                        "/api/v1/route/plan",
                        "/api/v1/trade/orders",
                        "/api/v1/trade/orders/*/pay",
                        "/api/v1/trade/orders/*/cancel").permitAll()
                // 后台页面与 H2 控制台
                .requestMatchers("/admin/**", "/h2-console/**", "/index.html", "/mini.html",
                        "/admin.html", "/db-design.html", "/assets/**", "/*.ico").permitAll()
                // 其余接口需要登录
                .anyRequest().authenticated())
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) ->
                        writeJson(response, HttpServletResponse.SC_UNAUTHORIZED,
                                Result.fail(ResultCode.UNAUTHORIZED, "登录状态已失效，请重新登录")))
                .accessDeniedHandler((request, response, deniedException) ->
                        writeJson(response, HttpServletResponse.SC_FORBIDDEN,
                                Result.fail(ResultCode.FORBIDDEN, "当前账号没有该操作权限")))
            )
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private void writeJson(HttpServletResponse response, int status, Result<?> body) throws java.io.IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}