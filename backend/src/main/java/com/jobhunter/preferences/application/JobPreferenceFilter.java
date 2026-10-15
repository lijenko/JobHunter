package com.jobhunter.preferences.application;

import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import com.jobhunter.matching.application.AffirmativeActionFilter;
import com.jobhunter.matching.domain.AffirmativeGroup;
import com.jobhunter.matching.domain.CareerTrack;
import com.jobhunter.preferences.domain.JobPreferences;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Aplica as {@link JobPreferences} a uma vaga: devolve as regras que a vaga não cumpre (vazio = visível).
 * Função pura, sem banco: usada na avaliação, na prévia das configurações e nos testes.
 */
public final class JobPreferenceFilter {

    public enum Rule { SCORE, SENIORITY, WORK_MODE, LOCATION, AFFIRMATIVE, AREA, OPERATIONAL, KEYWORD, COMPANY }

    public record Rejection(Rule rule, String message) {
    }

    public record Result(List<Rejection> rejections) {
        public boolean passes() {
            return rejections.isEmpty();
        }

        /** Motivos legíveis, para mostrar por que a vaga está oculta. */
        public String reason() {
            String text = rejections.stream().map(Rejection::message).collect(Collectors.joining("; "));
            return text.length() > 1000 ? text.substring(0, 1000) : text;
        }
    }

    private static final Pattern FOREIGN = Pattern.compile(
            "united states|\\busa\\b|\\bus\\b|canada|mexico|argentina|chile|colombia|portugal|spain|espanha"
                    + "|germany|alemanha|united kingdom|\\buk\\b|london|ireland|india|europe|emea|netherlands|poland"
                    + "|uruguay|uruguai|peru|paraguay|paraguai");
    private static final Pattern BRAZIL = Pattern.compile("\\b(brasil|brazil)\\b");
    private static final Pattern REMOTE_HINT = Pattern.compile("remot|home ?office|anywhere");
    /** Cidades "genéricas": não dizem onde a vaga fica. */
    private static final Pattern GENERIC_CITY = Pattern.compile(
            "^(brasil|brazil|remot\\w*|remote|anywhere|latam|america latina|home ?office|hibrid\\w*|hybrid"
                    + "|presencial|\\d+ (locations?|locais|localidades))$");
    private static final Pattern CITY_SEPARATOR = Pattern.compile("[,;|\u2014\u2013]| - ");

    private static final List<String> SAO_PAULO_METRO = List.of(
            "sao paulo", "barueri", "alphaville", "osasco", "santana de parnaiba", "carapicuiba", "cotia",
            "taboao da serra", "embu das artes", "itapecerica da serra", "jandira", "itapevi", "diadema",
            "sao bernardo do campo", "santo andre", "sao caetano do sul", "maua", "ribeirao pires", "guarulhos",
            "aruja", "itaquaquecetuba", "poa", "suzano", "mogi das cruzes", "ferraz de vasconcelos",
            "franco da rocha", "caieiras", "cajamar", "mairipora", "grande sao paulo");

    private JobPreferenceFilter() {
    }

    /** Todas as regras, inclusive o score mínimo ({@code score} é o score DO USUÁRIO para esta vaga). */
    public static Result evaluate(Job job, String companyName, Integer score, JobPreferences p) {
        return evaluate(job, companyName, score, p, true);
    }

    /**
     * Só as regras que não dependem do score (nível, local, afirmativas, área, termos, empresa): pré-filtro
     * barato antes de calcular o score do usuário.
     */
    public static Result hardRules(Job job, String companyName, JobPreferences p) {
        return evaluate(job, companyName, null, p, false);
    }

    private static Result evaluate(Job job, String companyName, Integer score, JobPreferences p, boolean checkScore) {
        List<Rejection> rejections = new ArrayList<>();

        if (checkScore && (score == null || score < p.minScore())) {
            rejections.add(new Rejection(Rule.SCORE,
                    "Score " + (score == null ? "—" : score) + " abaixo do mínimo " + p.minScore()));
        }

        Seniority seniority = job.getSeniority() == null ? Seniority.UNKNOWN : job.getSeniority();
        if (seniority == Seniority.UNKNOWN ? !p.includeUnknownSeniority() : !p.seniorities().contains(seniority)) {
            rejections.add(new Rejection(Rule.SENIORITY, "Nível " + seniorityLabel(seniority) + " não selecionado"));
        }

        locationRule(job, p, rejections);

        Set<AffirmativeGroup> groups = java.util.EnumSet.noneOf(AffirmativeGroup.class);
        groups.addAll(AffirmativeActionFilter.detect(job.getTitle(), job.getDescription()));
        com.jobhunter.ai.domain.JobInsight ai = job.insight();
        if (ai != null) {
            groups.addAll(ai.affirmativeTarget());
        }
        if (!AffirmativeActionFilter.isEligible(groups, p.eligibleGroups())) {
            rejections.add(new Rejection(Rule.AFFIRMATIVE, "Vaga afirmativa para " + groups.stream()
                    .map(AffirmativeGroup::label).collect(Collectors.joining(" / "))));
        }

        CareerTrack track = track(job.getCareerTrack());
        if (!p.tracks().contains(track)) {
            rejections.add(new Rejection(Rule.AREA, "Área " + track.label() + " não selecionada"));
        }

        if (p.hideOperational() && "OPERATIONAL".equals(job.getOpportunityType())) {
            rejections.add(new Rejection(Rule.OPERATIONAL, "Vaga operacional (suporte/chamados)"));
        }

        String title = normalize(job.getTitle());
        for (String keyword : p.excludedKeywords()) {
            if (containsWord(title, normalize(keyword))) {
                rejections.add(new Rejection(Rule.KEYWORD, "Título contém \"" + keyword + "\""));
                break;
            }
        }
        String company = normalize(companyName);
        for (String excluded : p.excludedCompanies()) {
            if (!company.isEmpty() && containsWord(company, normalize(excluded))) {
                rejections.add(new Rejection(Rule.COMPANY, "Empresa " + companyName + " excluída"));
                break;
            }
        }
        return new Result(rejections);
    }

    private static void locationRule(Job job, JobPreferences p, List<Rejection> out) {
        String location = normalize(job.getLocation());
        WorkMode mode = job.getWorkMode() == null ? WorkMode.UNKNOWN : job.getWorkMode();
        if (mode == WorkMode.FLEXIBLE) {
            mode = p.workModes().contains(WorkMode.HYBRID) ? WorkMode.HYBRID : WorkMode.REMOTE;
        }
        boolean foreign = FOREIGN.matcher(location).find() && !BRAZIL.matcher(location).find();
        String city = city(location);

        switch (mode) {
            case REMOTE -> remoteRule(p, foreign, out);
            case HYBRID, ONSITE -> {
                if (!p.workModes().contains(mode)) {
                    out.add(new Rejection(Rule.WORK_MODE, (mode == WorkMode.HYBRID ? "Híbrida" : "Presencial")
                            + " (modalidade não selecionada)"));
                } else if (foreign) {
                    out.add(new Rejection(Rule.LOCATION, "Vaga no exterior (" + job.getLocation() + ")"));
                } else if (city != null && !cityAccepted(city, p)) {
                    out.add(new Rejection(Rule.LOCATION, (mode == WorkMode.HYBRID ? "Híbrida" : "Presencial")
                            + " em " + job.getLocation() + " (fora das cidades escolhidas)"));
                }
            }
            default -> {
                if (!p.includeUnknownWorkMode()) {
                    out.add(new Rejection(Rule.WORK_MODE, "Modalidade não informada"));
                } else if (REMOTE_HINT.matcher(location).find()) {
                    remoteRule(p, foreign, out);
                } else if (foreign) {
                    if (!(p.workModes().contains(WorkMode.REMOTE) && p.remoteScope() == JobPreferences.RemoteScope.ANYWHERE)) {
                        out.add(new Rejection(Rule.LOCATION, "Vaga no exterior (" + job.getLocation() + ")"));
                    }
                } else if (city != null && !cityAccepted(city, p)) {
                    out.add(new Rejection(Rule.LOCATION, "Local " + job.getLocation() + " fora das cidades escolhidas"));
                }
            }
        }
    }

    private static void remoteRule(JobPreferences p, boolean foreign, List<Rejection> out) {
        if (!p.workModes().contains(WorkMode.REMOTE)) {
            out.add(new Rejection(Rule.WORK_MODE, "Remota (modalidade não selecionada)"));
        } else if (foreign && p.remoteScope() == JobPreferences.RemoteScope.BRAZIL) {
            out.add(new Rejection(Rule.LOCATION, "Remota para o exterior (só Brasil selecionado)"));
        }
    }

    /** Primeiro trecho do local ("São Paulo, SP, Brasil" → "sao paulo"); null quando não diz a cidade. */
    static String city(String normalizedLocation) {
        if (normalizedLocation.isBlank()) return null;
        String first = CITY_SEPARATOR.split(normalizedLocation, 2)[0].trim();
        return first.isEmpty() || GENERIC_CITY.matcher(first).matches() ? null : first;
    }

    private static boolean cityAccepted(String city, JobPreferences p) {
        if (p.onsiteLocations().isEmpty()) {
            return true;
        }
        for (String preferred : p.onsiteLocations()) {
            String normalized = normalize(preferred);
            if (containsWord(city, normalized)) {
                return true;
            }
            if (p.includeMetroRegion() && normalized.equals("sao paulo")
                    && SAO_PAULO_METRO.stream().anyMatch(metro -> containsWord(city, metro))) {
                return true;
            }
        }
        return false;
    }

    private static CareerTrack track(String name) {
        if (name == null) return CareerTrack.UNKNOWN;
        try {
            return CareerTrack.valueOf(name);
        } catch (IllegalArgumentException e) {
            return CareerTrack.UNKNOWN;
        }
    }

    public static String seniorityLabel(Seniority s) {
        return switch (s) {
            case INTERN -> "Estágio/Aprendiz";
            case TRAINEE -> "Trainee";
            case JUNIOR -> "Júnior";
            case MID -> "Pleno";
            case SENIOR -> "Sênior";
            case STAFF -> "Staff";
            case PRINCIPAL -> "Principal";
            case UNKNOWN -> "não identificado";
        };
    }

    private static boolean containsWord(String text, String term) {
        if (term.isBlank()) return false;
        return Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(term) + "(?![\\p{L}\\p{N}])").matcher(text).find();
    }

    static String normalize(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }
}
