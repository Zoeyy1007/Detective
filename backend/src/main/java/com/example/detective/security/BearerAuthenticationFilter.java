package com.example.detective.security;

import com.example.detective.service.AuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class BearerAuthenticationFilter extends OncePerRequestFilter {
    private final AuthService authService;
    private final SessionCookieService cookies;

    public BearerAuthenticationFilter(AuthService authService, SessionCookieService cookies) {
        this.authService = authService;
        this.cookies = cookies;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain
    ) throws ServletException, IOException {
        String rawToken = cookies.read(request);
        String header = request.getHeader("Authorization");
        if ((rawToken == null || rawToken.isBlank()) && header != null && header.startsWith("Bearer ")) {
            rawToken = header.substring(7).trim();
        }
        if (rawToken != null && !rawToken.isBlank()) {
            AuthenticatedUser user = authService.authenticate(rawToken);
            if (user != null) {
                List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                authorities.add(new SimpleGrantedAuthority("ROLE_PLAYER"));
                if (user.creatorActivated()) authorities.add(new SimpleGrantedAuthority("ROLE_CREATOR"));
                if (user.backstageAdmin()) authorities.add(new SimpleGrantedAuthority("ROLE_BACKSTAGE_ADMIN"));
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(user, null, authorities)
                );
            }
        }
        filterChain.doFilter(request, response);
    }
}
