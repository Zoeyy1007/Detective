package com.example.detective.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class SessionCookieService {
    static final String DEVELOPMENT_COOKIE_NAME = "detective_session";
    static final String SECURE_COOKIE_NAME = "__Host-detective_session";

    private final boolean secure;
    private final String cookieName;

    public SessionCookieService(@Value("${app.auth.cookie-secure:false}") boolean secure) {
        this.secure = secure;
        this.cookieName = secure ? SECURE_COOKIE_NAME : DEVELOPMENT_COOKIE_NAME;
    }

    public String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())) return cookie.getValue();
        }
        return null;
    }

    public String header(String token, Duration lifetime) {
        return cookie(token).maxAge(lifetime).build().toString();
    }

    public String clearHeader() {
        return cookie("").maxAge(Duration.ZERO).build().toString();
    }

    private ResponseCookie.ResponseCookieBuilder cookie(String value) {
        return ResponseCookie.from(cookieName, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/");
    }
}
