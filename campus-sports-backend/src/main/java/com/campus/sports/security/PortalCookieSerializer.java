package com.campus.sports.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.stereotype.Component;

@Component
public class PortalCookieSerializer implements CookieSerializer {
    private final CookieSerializer student = serializer(SessionPortal.STUDENT);
    private final CookieSerializer admin = serializer(SessionPortal.ADMIN);

    private static CookieSerializer serializer(SessionPortal portal) {
        var serializer = new DefaultCookieSerializer();
        serializer.setCookieName(portal.name() + "_SESSION");
        serializer.setCookiePath(portal.path);
        return serializer;
    }

    // 后台请求可能携带两个 Cookie。读取、登录换号和退出清理均只操作当前端。
    private CookieSerializer select(HttpServletRequest request) {
        return request.getServletPath().startsWith(SessionPortal.ADMIN.path + "/") ? admin : student;
    }

    @Override
    public List<String> readCookieValues(HttpServletRequest request) {
        return select(request).readCookieValues(request);
    }

    @Override
    public void writeCookieValue(CookieValue value) {
        select(value.getRequest()).writeCookieValue(value);
    }
}
