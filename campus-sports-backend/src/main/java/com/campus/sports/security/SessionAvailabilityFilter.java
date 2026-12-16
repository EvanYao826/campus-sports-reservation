package com.campus.sports.security;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

// Session lookup happens before the MVC exception handlers can return a JSON error.
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SessionAvailabilityFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (ServletException | RuntimeException ex) {
            if (response.isCommitted() || !redisFailure(ex)) throw ex;
            response.reset();
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"message\":\"会话或验证码服务暂不可用，请稍后重试\"}");
        }
    }

    private boolean redisFailure(Throwable cause) {
        for (Throwable e = cause; e != null; e = e.getCause()) {
            if (e instanceof RedisConnectionFailureException || e instanceof RedisSystemException
                    || e instanceof io.lettuce.core.RedisException) return true;
        }
        return false;
    }
}
