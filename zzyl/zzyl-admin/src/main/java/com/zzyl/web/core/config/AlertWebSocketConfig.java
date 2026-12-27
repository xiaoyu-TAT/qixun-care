package com.zzyl.web.core.config;

import com.zzyl.nursing.iot.AlertSocket;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * 注册报警推送的 WebSocket 处理器及握手请求的安全过滤链。
 *
 * @author zzyl
 */
@Configuration
@EnableWebSocket
public class AlertWebSocketConfig implements WebSocketConfigurer
{
    private final AlertSocket alerts;

    public AlertWebSocketConfig(AlertSocket alerts)
    {
        this.alerts = alerts;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry)
    {
        registry.addHandler(alerts, "/ws/alerts").addInterceptors(alerts);
    }

    /** 握手由 AlertSocket 校验一次性票据及当前登录状态，保留 Spring 的同源限制。 */
    @Bean
    @Order(2)
    public SecurityFilterChain alertHandshake(HttpSecurity http) throws Exception
    {
        return http.antMatcher("/ws/alerts")
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth.antMatchers(HttpMethod.GET, "/ws/alerts").permitAll().anyRequest().denyAll())
            .build();
    }
}
