package com.jobhunter.shared.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Segurança local: usuário único em memória.
 * Credenciais externalizadas (job-hunter.security.username / .password,
 * normalmente via variáveis de ambiente ADMIN_USERNAME / ADMIN_PASSWORD).
 * Se nenhuma senha for informada, uma senha aleatória é gerada e exibida no log.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    private final String username;
    private final String password;

    public SecurityConfig(@Value("${job-hunter.security.username:admin}") String username,
                          @Value("${job-hunter.security.password:}") String password) {
        this.username = username;
        this.password = password;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/login", "/error", "/favicon.ico").permitAll()
                        .anyRequest().authenticated())
                // Após o login volta para a página pedida (ex.: /app); sem página pedida, o painel
                .formLogin(form -> form.defaultSuccessUrl("/", false))
                .logout(Customizer.withDefaults())
                .httpBasic(Customizer.withDefaults());
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService(PasswordEncoder encoder) {
        String effectivePassword = password;
        if (effectivePassword == null || effectivePassword.isBlank()) {
            effectivePassword = java.util.UUID.randomUUID().toString();
            log.warn("Nenhuma senha configurada (job-hunter.security.password / ADMIN_PASSWORD). "
                    + "Senha gerada para esta execução: {}", effectivePassword);
        }
        var user = User.withUsername(username)
                .password(encoder.encode(effectivePassword))
                .roles("ADMIN")
                .build();
        return new InMemoryUserDetailsManager(user);
    }
}

