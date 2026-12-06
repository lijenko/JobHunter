package com.jobhunter.auth.presentation;

import com.jobhunter.auth.application.AuthProperties;
import com.jobhunter.auth.application.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService auth;
    private final AuthProperties properties;

    private final String operatorName;
    private final String contactEmail;

    public AuthController(AuthService auth, AuthProperties properties,
                          @org.springframework.beans.factory.annotation.Value("${job-hunter.legal.operator-name:}") String operatorName,
                          @org.springframework.beans.factory.annotation.Value("${job-hunter.legal.contact-email:}") String contactEmail) {
        this.operatorName = operatorName;
        this.contactEmail = contactEmail;
        this.auth = auth;
        this.properties = properties;
    }

    public record RegisterRequest(@NotBlank @Size(max = 200) String email,
                                  @NotBlank @Size(max = 128) String password,
                                  @Size(max = 150) String displayName,
                                  @Size(max = 100) String inviteCode,
                                  Boolean acceptTerms) {
    }

    public record ForgotRequest(@NotBlank @Size(max = 200) String email) {
    }

    public record ResetRequest(@NotBlank @Size(max = 200) String token, @NotBlank @Size(max = 128) String newPassword) {
    }

    @GetMapping("/providers")
    public Map<String, Object> providers() {
        return Map.of(
                "google", properties.googleEnabled(),
                "registrationEnabled", properties.registrationEnabled(),
                "inviteRequired", properties.inviteRequired(),
                "minPasswordLength", properties.minPasswordLength(),
                "termsVersion", com.jobhunter.account.domain.AppUser.CURRENT_TERMS_VERSION,
                "operatorName", operatorName,
                "contactEmail", contactEmail);
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> register(@Valid @RequestBody RegisterRequest request) {
        var user = auth.register(request.email(), request.password(), request.displayName(), request.inviteCode(),
                Boolean.TRUE.equals(request.acceptTerms()));
        return Map.of("email", user.getEmail());
    }

    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgot(@Valid @RequestBody ForgotRequest request) {
        auth.requestPasswordReset(request.email());
    }

    @PostMapping("/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody ResetRequest request) {
        auth.resetPassword(request.token(), request.newPassword());
    }
}
