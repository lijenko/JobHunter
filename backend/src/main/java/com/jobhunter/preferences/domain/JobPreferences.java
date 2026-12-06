package com.jobhunter.preferences.domain;

import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import com.jobhunter.matching.domain.AffirmativeGroup;
import com.jobhunter.matching.domain.CareerTrack;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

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

    public static final Set<WorkMode> CONFIGURABLE_WORK_MODES = EnumSet.of(WorkMode.REMOTE, WorkMode.HYBRID, WorkMode.ONSITE);

    public static final Set<Seniority> CONFIGURABLE_SENIORITIES = EnumSet.complementOf(EnumSet.of(Seniority.UNKNOWN));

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

    public static JobPreferences ownerInitial() {
        JobPreferences d = defaults();
        return new JobPreferences(1, d.seniorities(), d.includeUnknownSeniority(), d.workModes(),
                d.includeUnknownWorkMode(), List.of("São Paulo"), true, RemoteScope.BRAZIL,
                EnumSet.of(AffirmativeGroup.BLACK_BROWN), d.tracks(), d.hideOperational(), d.minScore(),
                d.excludedKeywords(), d.excludedCompanies());
    }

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
