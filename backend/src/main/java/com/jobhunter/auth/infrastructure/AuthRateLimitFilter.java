package com.jobhunter.auth.infrastructure;

import com.jobhunter.auth.application.AttemptLimiter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.www.BasicAuthenticationConverter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

public class AuthRateLimitFilter extends OncePerRequestFilter {
    private static final Set<String> PATHS = Set.of("/login", "/api/v1/auth/register",
            "/api/v1/auth/password/forgot", "/api/v1/auth/password/reset");

    private final AttemptLimiter limiter;
    private final BasicAuthenticationConverter basicConverter = new BasicAuthenticationConverter();

    public AuthRateLimitFilter(AttemptLimiter limiter) {
        this.limiter = limiter;
    }

    public static String ipKey(HttpServletRequest request) {
        return "ip:" + request.getRemoteAddr();
    }

    public static String emailKey(String email) {
        return "email:" + (email == null ? "" : email.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean hasBasicAuth(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        return header != null && header.regionMatches(true, 0, "Basic ", 0, 6);
    }

    private String basicUsername(HttpServletRequest request) {
        try {
            Authentication credentials = basicConverter.convert(request);
            return credentials == null ? null : credentials.getName();
        } catch (AuthenticationException malformed) {
            return null;
        }
    }

    private static boolean isAuthForm(HttpServletRequest request) {
        return "POST".equals(request.getMethod()) && PATHS.contains(path(request));
    }

    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isAuthForm(request) && !hasBasicAuth(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean basic = !isAuthForm(request);
        boolean login = !basic && "/login".equals(path(request));
        String username = basic ? basicUsername(request) : request.getParameter("username");
        try {
            limiter.check(ipKey(request));
            if (basic || login) {
                limiter.check(emailKey(username));
            }
        } catch (AttemptLimiter.TooManyAttemptsException e) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"status\":429,\"title\":\"Muitas tentativas\",\"detail\":\"" + e.getMessage() + "\"}");
            return;
        }
        if (!basic && !login) {
            limiter.record(ipKey(request));
        }
        chain.doFilter(request, response);
        if (basic && response.getStatus() == HttpServletResponse.SC_UNAUTHORIZED) {
            limiter.record(ipKey(request));
            limiter.record(emailKey(username));
        }
    }
}
