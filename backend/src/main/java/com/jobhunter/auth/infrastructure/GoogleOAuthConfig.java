package com.jobhunter.auth.infrastructure;

import com.jobhunter.account.domain.AppUser;
import com.jobhunter.auth.application.AuthProperties;
import com.jobhunter.auth.application.AuthService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/**
 * Login com Google (OpenID Connect). Só é ativado com GOOGLE_CLIENT_ID e GOOGLE_CLIENT_SECRET; a conta é
 * vinculada à existente pelo e-mail confirmado pelo Google ou criada (respeitando cadastro/convite).
 * O nome do usuário autenticado passa a ser o e-mail — o mesmo identificador do login por senha.
 */
@Configuration
@ConditionalOnExpression("'${job-hunter.auth.google-client-id:}' != '' and '${job-hunter.auth.google-client-secret:}' != ''")
public class GoogleOAuthConfig {

    @Bean
    ClientRegistrationRepository clientRegistrationRepository(AuthProperties properties) {
        return new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(properties.googleClientId())
                .clientSecret(properties.googleClientSecret())
                .scope("openid", "email", "profile")
                .build());
    }

    @Bean
    OAuth2UserService<OidcUserRequest, OidcUser> googleOidcUserService(AuthService authService) {
        OidcUserService delegate = new OidcUserService();
        return request -> {
            OidcUser google = delegate.loadUser(request);
            AppUser user;
            try {
                user = authService.loginWithGoogle(google.getSubject(), google.getEmail(),
                        Boolean.TRUE.equals(google.getEmailVerified()), google.getFullName());
            } catch (IllegalArgumentException e) {
                throw new OAuth2AuthenticationException(new OAuth2Error("access_denied"), e.getMessage());
            }
            if (!user.isEnabled()) {
                throw new OAuth2AuthenticationException(new OAuth2Error("access_denied"), "Conta desativada");
            }
            String accountEmail = user.getEmail();
            return new DefaultOidcUser(DatabaseUserDetailsService.authorities(user), google.getIdToken(),
                    google.getUserInfo(), "sub") {
                @Override
                public String getName() {
                    return accountEmail;
                }
            };
        };
    }
}
