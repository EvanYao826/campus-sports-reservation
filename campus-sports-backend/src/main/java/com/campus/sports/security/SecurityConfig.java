package com.campus.sports.security;

import java.util.Map;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Configuration
@RestControllerAdvice
public class SecurityConfig {
    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(a -> a
                .requestMatchers("/api/auth/profile").hasRole("PENDING")
                .requestMatchers("/api/auth/code", "/api/auth/register").anonymous()
                .requestMatchers("/api/auth/session", "/api/venues", "/api/venues/*/availability").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/activities", "/api/activities/{id}").permitAll()
                .requestMatchers("/api/admin/activities", "/api/admin/activities/**").hasRole("ADMIN")
                .requestMatchers("/api/admin/**").hasAnyRole("ADMIN","VENUE_MANAGER")
                .requestMatchers("/api/**").hasRole("STUDENT")
                .anyRequest().permitAll())
            .formLogin(f -> f.loginProcessingUrl("/api/auth/login")
                .successHandler((req,res,auth) -> res.setStatus(204))
                .failureHandler((req,res,ex) -> res.setStatus(401)))
            .logout(l -> l.logoutUrl("/api/auth/logout").logoutSuccessHandler((req,res,auth) -> res.setStatus(204)))
            .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex) -> res.setStatus(401))
                .accessDeniedHandler((req,res,ex) -> res.setStatus(403)))
            .build();
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> businessError(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason()));
    }
}
