package com.campus.sports.security;

import java.util.Set;
import org.springframework.security.core.Authentication;

public enum SessionPortal {
    STUDENT("/api", Set.of("ROLE_STUDENT", "ROLE_PENDING")),
    ADMIN("/api/admin", Set.of("ROLE_ADMIN", "ROLE_VENUE_MANAGER"));

    public final String path;
    private final Set<String> roles;

    SessionPortal(String path, Set<String> roles) {
        this.path = path;
        this.roles = roles;
    }

    public boolean accepts(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> roles.contains(a.getAuthority()));
    }
}
