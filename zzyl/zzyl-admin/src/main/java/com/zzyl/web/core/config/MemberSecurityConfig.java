package com.zzyl.web.core.config;

import java.io.IOException;
import java.util.List;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import com.alibaba.fastjson2.JSON;
import com.zzyl.common.core.domain.AjaxResult;
import com.zzyl.framework.security.filter.JwtAuthenticationTokenFilter;
import com.zzyl.nursing.service.MemberTokenService;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 小程序使用独立的安全链。管理端仍由原有的登录过滤器和 RBAC 授权。
 *
 * @author zzyl
 */
@Configuration
public class MemberSecurityConfig
{
    @Bean
    public FilterRegistrationBean<JwtAuthenticationTokenFilter> adminJwtRegistration(JwtAuthenticationTokenFilter filter)
    {
        // 管理端已在 SecurityConfig 注册此过滤器，禁止容器再把它挂到小程序路径。
        FilterRegistrationBean<JwtAuthenticationTokenFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    @Order(1)
    public SecurityFilterChain memberChain(HttpSecurity http, MemberTokenService tokens, CorsFilter cors) throws Exception
    {
        return http.antMatcher("/member/**")
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .antMatchers(HttpMethod.POST, "/member/user/login").permitAll()
                .antMatchers(HttpMethod.GET, "/member/roomTypes", "/member/roomTypes/*/photo").permitAll()
                .antMatchers(HttpMethod.GET, "/member/orders/project/page", "/member/orders/project/{id:[0-9]+}",
                    "/member/orders/project/{id:[0-9]+}/image").permitAll()
                .anyRequest().hasAuthority("MEMBER"))
            .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, cause) -> {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write(JSON.toJSONString(AjaxResult.error(401, "请先登录小程序")));
            }))
            .addFilterBefore(cors, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(new MemberAuthenticationFilter(tokens), UsernamePasswordAuthenticationFilter.class)
            .build();
    }

    private static class MemberAuthenticationFilter extends OncePerRequestFilter
    {
        private final MemberTokenService tokens;

        MemberAuthenticationFilter(MemberTokenService tokens)
        {
            this.tokens = tokens;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException
        {
            Long userId = tokens.readUserId(request.getHeader("Authorization"));
            if (userId != null)
            {
                // 复用 Spring Security 的线程上下文，由安全链在请求结束（含异常）时清理。
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    userId, null, List.of(new SimpleGrantedAuthority("MEMBER"))));
            }
            chain.doFilter(request, response);
        }
    }
}
