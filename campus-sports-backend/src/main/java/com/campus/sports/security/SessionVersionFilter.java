package com.campus.sports.security;

import com.campus.sports.mapper.AccountMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class SessionVersionFilter extends OncePerRequestFilter {
    private final AccountMapper accounts;
    private final SessionPortal portal;

    public SessionVersionFilter(AccountMapper accounts, SessionPortal portal) {
        this.accounts = accounts;
        this.portal = portal;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getServletPath().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()) {
            if (!portal.accepts(auth)) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            // 旧版会话没有版本标记，仅对从未停用或变更角色的账号保持兼容。
            String revision = auth.getAuthorities().stream().map(a -> a.getAuthority())
                    .filter(a -> a.startsWith("REV_")).findFirst().orElse("REV_0");
            Long current = accounts.sessionVersion(auth.getName());
            if (current == null || !revision.equals("REV_" + current)) {
                SecurityContextHolder.clearContext();
                var session = request.getSession(false);
                if (session != null) session.invalidate();
            }
        }
        chain.doFilter(request, response);
    }
}
