package com.jobhunter.account.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** Usuário da aplicação. Hoje existe só o dono (OWNER); a estrutura já comporta vários usuários. */
@Entity
@Table(name = "app_users")
public class AppUser {

    public enum Role { OWNER, USER }

    @Id
    private UUID id;

    @Column(nullable = false, length = 200, unique = true)
    private String email;

    @Column(length = 150)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** BCrypt; nulo para contas só com Google. */
    @Column(length = 100)
    private String passwordHash;

    /** Identificador estável da conta Google ("sub"), quando vinculada. */
    @Column(length = 100, unique = true)
    private String googleSubject;

    @Column(nullable = false)
    private boolean emailVerified;

    @Column(nullable = false)
    private boolean enabled = true;

    private Instant lastLoginAt;

    protected AppUser() {
    }

    public AppUser(String email, String displayName, Role role) {
        this.id = UUID.randomUUID();
        this.email = normalizeEmail(email);
        this.displayName = displayName;
        this.role = role;
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public Role getRole() { return role; }
    public Instant getCreatedAt() { return createdAt; }
    public String getPasswordHash() { return passwordHash; }
    public String getGoogleSubject() { return googleSubject; }
    public boolean isEmailVerified() { return emailVerified; }
    public boolean isEnabled() { return enabled; }
    public Instant getLastLoginAt() { return lastLoginAt; }

    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setGoogleSubject(String googleSubject) { this.googleSubject = googleSubject; }
    public void setEmailVerified(boolean emailVerified) { this.emailVerified = emailVerified; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public void markLogin() { this.lastLoginAt = Instant.now(); }
}
