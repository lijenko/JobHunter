package com.jobhunter.preferences.domain;

import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import com.jobhunter.matching.domain.AffirmativeGroup;
import com.jobhunter.matching.domain.CareerTrack;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Regras de quais vagas o usuário quer ver e receber (imutável). Vaga fora das regras fica oculta,
 * com o motivo registrado, e volta a aparecer se as regras mudarem.
 *
 * @param seniorities             níveis aceitos
 * @param includeUnknownSeniority aceitar vagas sem nível identificável no título/descrição
 * @param workModes               REMOTE, HYBRID e/ou ONSITE
 * @param includeUnknownWorkMode  aceitar vagas sem modalidade informada (o local ainda é checado)
 * @param onsiteLocations         cidades aceitas para híbrido/presencial (vazio = qualquer uma)
 * @param includeMetroRegion      "São Paulo" também aceita a região metropolitana (Barueri, Osasco...)
 * @param remoteScope             remoto só no Brasil ou em qualquer país
 * @param eligibleGroups          grupos de vagas afirmativas dos quais o usuário faz parte
 * @param tracks                  áreas aceitas
 * @param hideOperational         esconder vagas predominantemente operacionais (suporte N1/N2, chamados)
 * @param minScore                score mínimo de compatibilidade
 * @param excludedKeywords        termos que, no título, escondem a vaga
 * @param excludedCompanies       empresas que nunca devem aparecer
 */
public record JobPreferences(
        int version,
        Set<Seniority> seniorities,
        boolean includeUnknownSeniority,
        Set<WorkMode> workModes,
        boolean includeUnknownWorkMode,
        List<String> onsiteLocations,
        boolean includeMetroRegion,
        RemoteScope remoteScope,
        Set<AffirmativeGroup> eligibleGroups,
        Set<CareerTrack> tracks,
        boolean hideOperational,
        int minScore,
        List<String> excludedKeywords,
        List<String> excludedCompanies
) {

    public enum RemoteScope { BRAZIL, ANYWHERE }

    /** Modalidades configuráveis (FLEXIBLE e UNKNOWN são derivadas destas). */
    public static final Set<WorkMode> CONFIGURABLE_WORK_MODES = EnumSet.of(WorkMode.REMOTE, WorkMode.HYBRID, WorkMode.ONSITE);

    /** Níveis configuráveis (UNKNOWN é controlado por includeUnknownSeniority). */
    public static final Set<Seniority> CONFIGURABLE_SENIORITIES = EnumSet.complementOf(EnumSet.of(Seniority.UNKNOWN));

    /** Áreas configuráveis (UNKNOWN = trilha não identificada). */
    public static final Set<CareerTrack> CONFIGURABLE_TRACKS = EnumSet.allOf(CareerTrack.class);

    public JobPreferences {
        seniorities = seniorities == null ? EnumSet.noneOf(Seniority.class) : Set.copyOf(seniorities);
        workModes = workModes == null ? EnumSet.noneOf(WorkMode.class) : Set.copyOf(workModes);
        onsiteLocations = onsiteLocations == null ? List.of() : List.copyOf(onsiteLocations);
        remoteScope = remoteScope == null ? RemoteScope.BRAZIL : remoteScope;
        eligibleGroups = eligibleGroups == null ? EnumSet.noneOf(AffirmativeGroup.class) : Set.copyOf(eligibleGroups);
        tracks = tracks == null ? EnumSet.noneOf(CareerTrack.class) : Set.copyOf(tracks);
        minScore = Math.max(0, Math.min(100, minScore));
        excludedKeywords = excludedKeywords == null ? List.of() : List.copyOf(excludedKeywords);
        excludedCompanies = excludedCompanies == null ? List.of() : List.copyOf(excludedCompanies);
    }

    /**
     * Regras iniciais do DONO da instância, como ele pediu: júnior/trainee; híbrido ou presencial em
     * São Paulo (com região metropolitana) ou remoto no Brasil; vagas afirmativas só para pessoas negras
     * (pretas e pardas) — com consentimento registrado na criação, revogável na tela de Configurações.
     */
    public static JobPreferences ownerInitial() {
        JobPreferences d = defaults();
        return new JobPreferences(1, d.seniorities(), d.includeUnknownSeniority(), d.workModes(),
                d.includeUnknownWorkMode(), List.of("São Paulo"), true, RemoteScope.BRAZIL,
                EnumSet.of(AffirmativeGroup.BLACK_BROWN), d.tracks(), d.hideOperational(), d.minScore(),
                d.excludedKeywords(), d.excludedCompanies());
    }

    /**
     * Padrão para usuários novos: júnior/trainee, qualquer modalidade e cidade, remoto no Brasil, todas as
     * áreas de tecnologia, score mínimo 60 e NENHUM grupo de vaga afirmativa (escolha opcional, com
     * consentimento explícito — dado sensível).
     */
    public static JobPreferences defaults() {
        return new JobPreferences(
                1,
                EnumSet.of(Seniority.TRAINEE, Seniority.JUNIOR),
                true,
                EnumSet.of(WorkMode.REMOTE, WorkMode.HYBRID, WorkMode.ONSITE),
                true,
                List.of(),
                true,
                RemoteScope.BRAZIL,
                EnumSet.noneOf(AffirmativeGroup.class),
                EnumSet.complementOf(EnumSet.of(CareerTrack.NON_TECH)),
                false,
                60,
                List.of(),
                List.of());
    }
}
