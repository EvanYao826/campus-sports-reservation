package com.campus.sports.config;

import com.campus.sports.mapper.AccountMapper;
import com.campus.sports.security.SessionVersionFilter;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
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
    SecurityFilterChain security(HttpSecurity http, AccountMapper accounts) throws Exception {
        return http.addFilterBefore(new SessionVersionFilter(accounts), CsrfFilter.class)
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/auth/profile").hasRole("PENDING")
                .requestMatchers("/api/auth/code", "/api/auth/register").anonymous()
                .requestMatchers("/api/auth/session", "/api/venues", "/api/venues/*/availability").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/venue-photos/{key}", "/api/activities", "/api/activities/{id}").permitAll()
                .requestMatchers("/api/admin/categories/**", "/api/admin/activities/**", "/api/admin/users/**", "/api/admin/roles/**").hasRole("ADMIN")
                .requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "VENUE_MANAGER")
                .requestMatchers("/api/**").hasRole("STUDENT")
                .anyRequest().permitAll())
            .formLogin(f -> f.loginProcessingUrl("/api/auth/login")
                .successHandler((req, res, auth) -> res.setStatus(204))
                .failureHandler((req, res, ex) -> res.setStatus(401)))
            .logout(l -> l.logoutUrl("/api/auth/logout").logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
            .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> res.setStatus(401))
                .accessDeniedHandler((req, res, ex) -> res.setStatus(403)))
            .build();
    }
}
