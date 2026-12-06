package com.jobhunter.preferences.application;

import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import com.jobhunter.matching.domain.AffirmativeGroup;
import com.jobhunter.matching.domain.CareerTrack;
import com.jobhunter.preferences.domain.JobPreferences;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** DTOs da API de configurações. */
public final class SettingsDtos {

    private SettingsDtos() {
    }

    public record SettingsRequest(
            @NotNull Set<Seniority> seniorities,
            boolean includeUnknownSeniority,
            @NotNull Set<WorkMode> workModes,
            boolean includeUnknownWorkMode,
            @NotNull @Size(max = 30) List<@Size(max = 100) String> onsiteLocations,
            boolean includeMetroRegion,
            @NotNull JobPreferences.RemoteScope remoteScope,
            @NotNull Set<AffirmativeGroup> eligibleGroups,
            @NotNull Set<CareerTrack> tracks,
            boolean hideOperational,
            @Min(0) @Max(100) int minScore,
            @NotNull @Size(max = 100) List<@Size(max = 100) String> excludedKeywords,
            @NotNull @Size(max = 100) List<@Size(max = 150) String> excludedCompanies,
            /** Consentimento explícito para guardar os grupos de vagas afirmativas (obrigatório se houver grupos). */
            boolean sensitiveDataConsent,
            @Size(max = 100) String telegramChatId,
            Boolean notificationsEnabled,
            /** Resumo diário com as melhores vagas novas (nulo = mantém). */
            Boolean digestEnabled,
            @Min(0) @Max(23) Integer digestHour
    ) {
        public JobPreferences toPreferences(int version) {
            if (!eligibleGroups.isEmpty() && !sensitiveDataConsent) {
                throw new IllegalArgumentException("Para marcar grupos de vagas afirmativas é preciso consentir com o "
                        + "armazenamento desse dado sensível (sensitiveDataConsent: true)");
            }
            Set<WorkMode> modes = new java.util.HashSet<>(workModes);
            modes.retainAll(JobPreferences.CONFIGURABLE_WORK_MODES);
            Set<Seniority> levels = new java.util.HashSet<>(seniorities);
            levels.retainAll(JobPreferences.CONFIGURABLE_SENIORITIES);
            if (levels.isEmpty() && !includeUnknownSeniority) {
                throw new IllegalArgumentException("Selecione ao menos um nível (ou aceite vagas sem nível informado)");
            }
            if (modes.isEmpty()) {
                throw new IllegalArgumentException("Selecione ao menos uma modalidade de trabalho");
            }
            if (tracks.isEmpty()) {
                throw new IllegalArgumentException("Selecione ao menos uma área");
            }
            return new JobPreferences(version, levels, includeUnknownSeniority, modes, includeUnknownWorkMode,
                    clean(onsiteLocations), includeMetroRegion, remoteScope, eligibleGroups, tracks, hideOperational,
                    minScore, clean(excludedKeywords), clean(excludedCompanies));
        }

        private static List<String> clean(List<String> values) {
            return values.stream().filter(v -> v != null && !v.isBlank()).map(String::trim).distinct().toList();
        }
    }

    public record SettingsView(JobPreferences preferences, int version, Instant updatedAt,
                               Instant sensitiveConsentAt, String telegramChatId, boolean notificationsEnabled,
                               boolean digestEnabled, int digestHour) {
    }

    public record Option(String value, String label, String description) {
    }

    public record Options(
            List<Option> seniorities,
            List<Option> workModes,
            List<Option> remoteScopes,
            List<Option> affirmativeGroups,
            List<Option> tracks,
            JobPreferences defaults
    ) {
    }

    /**
     * Prévia: quantas das vagas já coletadas ficariam visíveis com as regras propostas.
     * {@code hiddenByRule} conta cada regra que esconde vagas (uma vaga pode violar várias).
     */
    public record Preview(int evaluatedJobs, int currentlyVisible, int visible, int hidden,
                          Map<JobPreferenceFilter.Rule, Integer> hiddenByRule, List<String> examples) {
    }
}
