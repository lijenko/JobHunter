package com.jobhunter.auth.infrastructure;

import com.jobhunter.auth.application.AttemptLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

public class AuthRateLimitFilter extends OncePerRequestFilter {
    private static final Set<String> PATHS = Set.of("/login", "/api/v1/auth/register",
            "/api/v1/auth/password/forgot", "/api/v1/auth/password/reset");

    private final AttemptLimiter limiter;

    public AuthRateLimitFilter(AttemptLimiter limiter) {
        this.limiter = limiter;
    }

    public static String ipKey(HttpServletRequest request) {
        return "ip:" + request.getRemoteAddr();
    }

    public static String emailKey(String email) {
        return "email:" + (email == null ? "" : email.trim().toLowerCase(Locale.ROOT));
    }

    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) || !PATHS.contains(path(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean login = "/login".equals(path(request));
        try {
            limiter.check(ipKey(request));
            if (login) {
                limiter.check(emailKey(request.getParameter("username")));
            }
        } catch (AttemptLimiter.TooManyAttemptsException e) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"status\":429,\"title\":\"Muitas tentativas\",\"detail\":\"" + e.getMessage() + "\"}");
            return;
        }
        if (!login) {
            limiter.record(ipKey(request));
        }
        chain.doFilter(request, response);
    }
}
