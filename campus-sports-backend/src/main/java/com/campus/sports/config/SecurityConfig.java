package com.campus.sports.config;

import com.campus.sports.mapper.AccountMapper;
import com.campus.sports.security.SessionPortal;
import com.campus.sports.security.SessionVersionFilter;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @Order(1)
    SecurityFilterChain adminSecurity(HttpSecurity http, AccountMapper accounts, AuthenticationConfiguration config) throws Exception {
        http.securityMatcher("/api/admin/**").authorizeHttpRequests(a -> a
                .requestMatchers("/api/admin/auth/session").permitAll()
                .requestMatchers("/api/admin/announcements/**", "/api/admin/categories/**", "/api/admin/activities/**", "/api/admin/users/**", "/api/admin/roles/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/admin/orders/**", "/api/admin/refunds/**").hasRole("ADMIN")
                .anyRequest().hasAnyRole("ADMIN", "VENUE_MANAGER"));
        return configure(http, accounts, config.getAuthenticationManager(), SessionPortal.ADMIN);
    }

    @Bean
    SecurityFilterChain studentSecurity(HttpSecurity http, AccountMapper accounts, AuthenticationConfiguration config) throws Exception {
        http.authorizeHttpRequests(a -> a
                .requestMatchers("/api/auth/profile").hasRole("PENDING")
                .requestMatchers("/api/auth/code", "/api/auth/register").anonymous()
                .requestMatchers("/api/auth/session", "/api/venues", "/api/venues/*/availability").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/announcements", "/api/announcements/{id}", "/api/venues/popular", "/api/venues/*/reviews", "/api/venue-photos/{key}", "/api/activities", "/api/activities/{id}").permitAll()
                .requestMatchers("/api/**").hasRole("STUDENT")
                .anyRequest().permitAll());
        return configure(http, accounts, config.getAuthenticationManager(), SessionPortal.STUDENT);
    }

    private SecurityFilterChain configure(HttpSecurity http, AccountMapper accounts,
                                          AuthenticationManager manager, SessionPortal portal) throws Exception {
        return http.addFilterBefore(new SessionVersionFilter(accounts, portal), CsrfFilter.class)
            .requestCache(cache -> cache.disable())
            .authenticationManager(token -> {
                var auth = manager.authenticate(token);
                // 在 Spring Security 写入会话之前拒绝走错入口的账号。
                if (!portal.accepts(auth)) throw new BadCredentialsException("账号或密码错误");
                return auth;
            })
            .formLogin(f -> f.loginProcessingUrl(portal.path + "/auth/login")
                .successHandler((req, res, auth) -> res.setStatus(204))
                .failureHandler((req, res, ex) -> res.setStatus(401)))
            .logout(l -> l.logoutUrl(portal.path + "/auth/logout").logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
            .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> res.setStatus(401))
                .accessDeniedHandler((req, res, ex) -> res.setStatus(403)))
            .build();
    }
}
