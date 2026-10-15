package com.jobhunter.preferences.domain;

import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import com.jobhunter.matching.domain.AffirmativeGroup;
import com.jobhunter.matching.domain.CareerTrack;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Configurações de vagas de um usuário (uma linha por usuário). Listas guardadas como texto. */
@Entity
@Table(name = "user_settings")
public class UserSettings {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID userId;

    @Column(nullable = false, length = 200)
    private String allowedSeniorities;

    @Column(nullable = false)
    private boolean includeUnknownSeniority;

    @Column(nullable = false, length = 100)
    private String allowedWorkModes;

    @Column(nullable = false)
    private boolean includeUnknownWorkMode;

    @Column(length = 2000)
    private String onsiteLocations;

    @Column(nullable = false)
    private boolean includeMetroRegion;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private JobPreferences.RemoteScope remoteScope;

    @Column(length = 500)
    private String eligibleAffirmativeGroups;

    @Column(nullable = false, length = 1000)
    private String allowedTracks;

    @Column(nullable = false)
    private boolean hideOperational;

    @Column(nullable = false)
    private int minScore;

    @Column(length = 4000)
    private String excludedKeywords;

    @Column(length = 4000)
    private String excludedCompanies;

    @Column(nullable = false)
    private int version;

    /** Consentimento explícito para guardar grupos de vagas afirmativas (dados sensíveis — LGPD art. 11). */
    private Instant sensitiveConsentAt;

    /** Chat do Telegram do usuário (o dono herda TELEGRAM_CHAT_ID quando vazio). */
    @Column(length = 100)
    private String telegramChatId;

    @Column(nullable = false)
    private boolean notificationsEnabled = true;

    /** Resumo diário: as melhores vagas novas, uma vez por dia em {@code digestHour} (horário de Brasília). */
    @Column(nullable = false)
    private boolean digestEnabled;

    @Column(nullable = false)
    private int digestHour = 8;

    private Instant lastDigestAt;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected UserSettings() {
    }

    public UserSettings(UUID userId, JobPreferences preferences) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.version = 0;
        apply(preferences);
        this.version = 1;
    }

    /** Aplica novas regras e incrementa a versão. */
    public void apply(JobPreferences p) {
        this.allowedSeniorities = csv(p.seniorities());
        this.includeUnknownSeniority = p.includeUnknownSeniority();
        this.allowedWorkModes = csv(p.workModes());
        this.includeUnknownWorkMode = p.includeUnknownWorkMode();
        this.onsiteLocations = lines(p.onsiteLocations());
        this.includeMetroRegion = p.includeMetroRegion();
        this.remoteScope = p.remoteScope();
        this.eligibleAffirmativeGroups = csv(p.eligibleGroups());
        this.allowedTracks = csv(p.tracks());
        this.hideOperational = p.hideOperational();
        this.minScore = p.minScore();
        this.excludedKeywords = lines(p.excludedKeywords());
        this.excludedCompanies = lines(p.excludedCompanies());
        this.version++;
        this.updatedAt = Instant.now();
    }

    public JobPreferences toPreferences() {
        return new JobPreferences(
                version,
                enums(allowedSeniorities, Seniority.class),
                includeUnknownSeniority,
                enums(allowedWorkModes, WorkMode.class),
                includeUnknownWorkMode,
                list(onsiteLocations),
                includeMetroRegion,
                remoteScope,
                enums(eligibleAffirmativeGroups, AffirmativeGroup.class),
                enums(allowedTracks, CareerTrack.class),
                hideOperational,
                minScore,
                list(excludedKeywords),
                list(excludedCompanies));
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public int getVersion() { return version; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getSensitiveConsentAt() { return sensitiveConsentAt; }
    public String getTelegramChatId() { return telegramChatId; }
    public boolean isNotificationsEnabled() { return notificationsEnabled; }

    /** Registra (ou revoga) o consentimento. Revogar apaga os grupos guardados. */
    public void setSensitiveConsent(boolean consent) {
        if (consent && sensitiveConsentAt == null) {
            sensitiveConsentAt = Instant.now();
        } else if (!consent) {
            sensitiveConsentAt = null;
            eligibleAffirmativeGroups = "";
        }
    }

    public void setTelegramChatId(String telegramChatId) {
        this.telegramChatId = telegramChatId == null || telegramChatId.isBlank() ? null : telegramChatId.trim();
    }

    public void setNotificationsEnabled(boolean notificationsEnabled) { this.notificationsEnabled = notificationsEnabled; }

    public boolean isDigestEnabled() { return digestEnabled; }
    public int getDigestHour() { return digestHour; }
    public Instant getLastDigestAt() { return lastDigestAt; }
    public void setDigestEnabled(boolean digestEnabled) { this.digestEnabled = digestEnabled; }
    public void setDigestHour(int digestHour) { this.digestHour = Math.max(0, Math.min(23, digestHour)); }
    public void markDigestSent(Instant at) { this.lastDigestAt = at; }

    private static String csv(Collection<? extends Enum<?>> values) {
        return values.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    }

    private static String lines(List<String> values) {
        return values.stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().collect(Collectors.joining("\n"));
    }

    private static List<String> list(String text) {
        if (text == null || text.isBlank()) return List.of();
        return Arrays.stream(text.split("\n")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    /** Ignora nomes desconhecidos (ex.: enum renomeado em versão futura). */
    private static <E extends Enum<E>> Set<E> enums(String csv, Class<E> type) {
        Set<E> result = EnumSet.noneOf(type);
        if (csv == null || csv.isBlank()) return result;
        for (String name : csv.split(",")) {
            try {
                result.add(Enum.valueOf(type, name.trim()));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return result;
    }
}
