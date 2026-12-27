package com.jobhunter.shared.security;

import com.jobhunter.auth.application.AttemptLimiter;
import com.jobhunter.auth.application.AuthService;
import com.jobhunter.auth.infrastructure.AuthRateLimitFilter;
import com.jobhunter.auth.infrastructure.SpaCsrfTokenRequestHandler;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.io.IOException;
import java.util.Set;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    static final String LOGIN_PAGE = "/app/#/login";
    static final String HOME_PAGE = "/app/#/radar";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "TRACE", "OPTIONS");
    static final String APP_CSP = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
            + "img-src 'self' data: https:; font-src 'self' data:; connect-src 'self'; object-src 'none'; "
            + "base-uri 'self'; frame-ancestors 'self'; form-action 'self' https://accounts.google.com";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, AttemptLimiter limiter, AuthService authService,
                                                   ObjectProvider<ClientRegistrationRepository> google,
                                                   ObjectProvider<OAuth2UserService<OidcUserRequest, OidcUser>> googleUsers)
            throws Exception {
        RequestMatcher api = new AntPathRequestMatcher("/api/**");

        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                        .requireCsrfProtectionMatcher(request -> !SAFE_METHODS.contains(request.getMethod())
                                && !hasBasicAuth(request))
                        .ignoringRequestMatchers(new AntPathRequestMatcher("/h2-console/**")))
                .addFilterBefore(new AuthRateLimitFilter(limiter), CsrfFilter.class)
                .headers(headers -> headers
                        .frameOptions(frame -> frame.sameOrigin())
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy",
                                "camera=(), microphone=(), geolocation=(), payment=()"))
                        .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                                new NegatedRequestMatcher(new AntPathRequestMatcher("/h2-console/**")),
                                new StaticHeadersWriter("Content-Security-Policy", APP_CSP))))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/error", "/favicon.ico", "/login",
                                "/app", "/app/", "/app/**", "/api/v1/auth/**", "/oauth2/**", "/login/oauth2/**").permitAll()
                        .requestMatchers("/api/v1/admin/**", "/h2-console/**", "/actuator/**").hasRole("OWNER")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage(LOGIN_PAGE)
                        .loginProcessingUrl("/login")
                        .successHandler((request, response, authentication) ->
                                onLoginSuccess(request, response, authentication, limiter, authService))
                        .failureHandler((request, response, exception) -> {
                            limiter.record(AuthRateLimitFilter.ipKey(request));
                            limiter.record(AuthRateLimitFilter.emailKey(request.getParameter("username")));
                            if (wantsJson(request)) {
                                problem(response, HttpStatus.UNAUTHORIZED, "Login inválido", "E-mail ou senha incorretos");
                            } else {
                                response.sendRedirect("/app/#/login?error");
                            }
                        })
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessHandler((request, response, authentication) -> {
                            if (wantsJson(request)) {
                                response.setStatus(HttpStatus.NO_CONTENT.value());
                            } else {
                                response.sendRedirect("/app/#/login?logout");
                            }
                        }))
                .httpBasic(Customizer.withDefaults())
                .exceptionHandling(ex -> ex
                        .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), api)
                        .defaultAuthenticationEntryPointFor(new LoginUrlAuthenticationEntryPoint(LOGIN_PAGE),
                                request -> true));

        ClientRegistrationRepository registrations = google.getIfAvailable();
        if (registrations != null) {
            OAuth2UserService<OidcUserRequest, OidcUser> userService = googleUsers.getIfAvailable();
            http.oauth2Login(oauth -> oauth
                    .loginPage(LOGIN_PAGE)
                    .clientRegistrationRepository(registrations)
                    .userInfoEndpoint(info -> info.oidcUserService(userService))
                    .defaultSuccessUrl(HOME_PAGE, false)
                    .failureHandler((request, response, exception) -> response.sendRedirect("/app/#/login?google-error")));
        }
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static void onLoginSuccess(HttpServletRequest request, HttpServletResponse response,
                                       Authentication authentication, AttemptLimiter limiter, AuthService authService)
            throws IOException, ServletException {
        limiter.reset(AuthRateLimitFilter.emailKey(authentication.getName()));
        authService.recordLogin(authentication.getName());
        if (wantsJson(request)) {
            response.setStatus(HttpStatus.OK.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"email\":\"" + authentication.getName().replace("\"", "") + "\"}");
        } else {
            SavedRequestAwareAuthenticationSuccessHandler redirect = new SavedRequestAwareAuthenticationSuccessHandler();
            redirect.setDefaultTargetUrl(HOME_PAGE);
            redirect.onAuthenticationSuccess(request, response, authentication);
        }
    }

    private static boolean hasBasicAuth(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        return header != null && header.regionMatches(true, 0, "Basic ", 0, 6);
    }

    static boolean wantsJson(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        return "XMLHttpRequest".equals(request.getHeader("X-Requested-With"))
                || (accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE));
    }

    private static void problem(HttpServletResponse response, HttpStatus status, String title, String detail)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"status\":" + status.value() + ",\"title\":\"" + title + "\",\"detail\":\""
                + detail + "\"}");
    }
}