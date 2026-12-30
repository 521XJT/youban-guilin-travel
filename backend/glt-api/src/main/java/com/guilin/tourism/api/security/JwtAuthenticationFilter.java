package com.guilin.tourism.api.security;

import com.guilin.tourism.common.security.LoginUser;
import com.guilin.tourism.service.security.AuthService;
import com.guilin.tourism.service.security.JwtTokenProvider;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * JWT 认证过滤器：从 Authorization: Bearer 头解析登录态，塞进 SecurityContext。
 * token 无效时不抛异常，交给后面的授权规则决定能不能匿名访问。
 *
 * <p>权限不信任 token 里的快照：解析出 userId 后回库重新装配登录上下文。
 * 否则管理员刚改完角色权限，已登录的账号要等 token 过期（默认 8 小时）才生效。</p>
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String HEADER = "Authorization";
    private static final String PREFIX = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;
    private final AuthService authService;

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider, AuthService authService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.authService = authService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HEADER);
        if (header != null && header.startsWith(PREFIX)) {
            LoginUser user = currentUser(header.substring(PREFIX.length()).trim());
            if (user != null) {
                List<GrantedAuthority> authorities = new ArrayList<>();
                for (String perm : user.getPermissions()) {
                    authorities.add(new SimpleGrantedAuthority(perm));
                }
                if (user.getRoleCode() != null) {
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + user.getRoleCode()));
                }
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(user, null, authorities);
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }
        filterChain.doFilter(request, response);
    }

    /**
     * 解析 token 并以数据库为准重新装配登录态。
     * 账号被删除 / 停用时返回 null（按未登录处理），避免旧 token 继续拥有权限。
     */
    private LoginUser currentUser(String token) {
        LoginUser parsed = jwtTokenProvider.parseToken(token);
        if (parsed == null) {
            return null;
        }
        try {
            return authService.loadLoginUser(parsed.getUserId());
        } catch (RuntimeException e) {
            log.debug("token 对应的账号已不可用：userId={}，{}", parsed.getUserId(), e.getMessage());
            return null;
        }
    }
}
