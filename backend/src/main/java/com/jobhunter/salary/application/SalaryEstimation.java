package com.jobhunter.salary.application;

import com.jobhunter.matching.domain.CareerTrack;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Estimativa salarial a partir de vagas comparáveis que DIVULGARAM salário. Não inventa números: sem amostras
 * suficientes, a estimativa é "indisponível". Primeiro tenta o mesmo nível e a mesma área; com poucas amostras,
 * o mesmo nível em qualquer área de tecnologia (confiança menor). Estágio e bolsa não entram para vagas efetivas.
 */
public final class SalaryEstimation {

    public enum Status { DISCLOSED, ESTIMATED, UNAVAILABLE }

    public enum Confidence { ALTA, MODERADA, BAIXA }

    /** Abaixo disso, para vaga efetiva, o valor provavelmente não é salário mensal (VR, hora, erro de leitura). */
    static final int MIN_PLAUSIBLE_MONTHLY = 1500;
    private static final Set<String> NOT_EMPLOYMENT = Set.of("ESTAGIO", "BOLSA");
    private static final int MAX_SOURCES = 8;

    /** Uma vaga com salário divulgado. */
    public record Sample(String title, String company, String track, String seniority, String contractType,
                         String location, int amountMin, int amountMax, String url, Instant observedAt) {
        int midpoint() {
            return (amountMin + amountMax) / 2;
        }
    }

    public record Source(String title, String company, int amountMin, int amountMax, String contractType,
                         String location, String url, Instant observedAt) {
    }

    public record Estimate(Status status, Confidence confidence, String basis, int sampleSize,
                           Integer marketMin, Integer marketMax, Integer likelyMin, Integer likelyMax,
                           Integer suggestedAsk, List<String> notes, List<Source> sources, String unavailableReason) {

        public static Estimate disclosed(int min, int max) {
            return new Estimate(Status.DISCLOSED, null, "Salário divulgado pela vaga", 0, min, max, min, max, null,
                    List.of(), List.of(), null);
        }

        static Estimate unavailable(String reason) {
            return new Estimate(Status.UNAVAILABLE, null, null, 0, null, null, null, null, null, List.of(), List.of(),
                    reason);
        }

        /** Texto curto para alertas e listas. */
        public String shortLabel() {
            return switch (status) {
                case DISCLOSED -> null;
                case UNAVAILABLE -> "Estimativa indisponível (" + unavailableReason + ")";
                case ESTIMATED -> "Estimativa R$ " + brl(marketMin) + "–" + brl(marketMax) + " (mais provável R$ "
                        + brl(likelyMin) + "–" + brl(likelyMax) + "; confiança " + confidence.name().toLowerCase()
                        + ", " + sampleSize + " vagas comparáveis)";
            };
        }
    }

    private SalaryEstimation() {
    }

    public static Estimate estimate(String seniority, String track, String contractType, List<Sample> samples,
                                    int minSamples) {
        if (seniority == null || "UNKNOWN".equals(seniority)) {
            return Estimate.unavailable("nível da vaga não identificado");
        }
        if ("NON_TECH".equals(track)) {
            return Estimate.unavailable("vaga fora de tecnologia");
        }
        boolean intern = "INTERN".equals(seniority);
        List<Sample> sameLevel = samples.stream()
                .filter(s -> !"NON_TECH".equals(s.track()))
                .filter(s -> intern
                        ? "INTERN".equals(s.seniority()) || "ESTAGIO".equals(s.contractType())
                        : seniority.equals(s.seniority())
                        && (s.contractType() == null || !NOT_EMPLOYMENT.contains(s.contractType()))
                        && s.midpoint() >= MIN_PLAUSIBLE_MONTHLY)
                .toList();

        boolean specificTrack = track != null && !"UNKNOWN".equals(track) && !"OTHER_TECH".equals(track);
        List<Sample> chosen = specificTrack ? sameLevel.stream().filter(s -> track.equals(s.track())).toList() : List.of();
        boolean broadened = false;
        if (chosen.size() < minSamples) {
            chosen = sameLevel;
            broadened = specificTrack;
        }
        if (chosen.size() < minSamples) {
            return Estimate.unavailable("só " + chosen.size() + " vaga(s) comparável(is) com salário divulgado");
        }

        List<String> notes = new ArrayList<>();
        List<Sample> kept = withoutOutliers(chosen);
        if (kept.size() < chosen.size()) {
            notes.add((chosen.size() - kept.size()) + " valor(es) muito fora do padrão desconsiderado(s)");
        }
        List<Integer> values = kept.stream().map(Sample::midpoint).sorted().toList();
        int n = values.size();

        String levelLabel = levelLabel(seniority);
        String basis = broadened || !specificTrack
                ? levelLabel + " · tecnologia (todas as áreas)"
                : levelLabel + " · " + trackLabel(track);
        if (broadened) {
            notes.add("Poucas vagas de " + trackLabel(track) + " com salário divulgado: usei vagas " + levelLabel.toLowerCase()
                    + " de todas as áreas de tecnologia");
        }
        long pj = kept.stream().filter(s -> "PJ".equals(s.contractType())).count();
        if (pj > 0) {
            notes.add(pj + " de " + n + " amostra(s) são PJ (valor bruto costuma ser maior que CLT)");
        }
        if ("PJ".equals(contractType)) {
            notes.add("Esta vaga é PJ: compare com o valor bruto, sem benefícios e encargos da CLT");
        }
        notes.add("Valores mensais brutos de vagas com salário divulgado nos últimos 180 dias, em todo o Brasil");

        Confidence confidence = !broadened && specificTrack && n >= 10 ? Confidence.ALTA
                : (!broadened && specificTrack && n >= 5) || n >= 10 ? Confidence.MODERADA
                : Confidence.BAIXA;

        List<Source> sources = kept.stream()
                .sorted(Comparator.comparing(Sample::observedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(MAX_SOURCES)
                .map(s -> new Source(s.title(), s.company(), s.amountMin(), s.amountMax(), s.contractType(),
                        s.location(), s.url(), s.observedAt()))
                .toList();

        return new Estimate(Status.ESTIMATED, confidence, basis, n,
                round(percentile(values, 0.25)), round(percentile(values, 0.75)),
                round(percentile(values, 0.40)), round(percentile(values, 0.60)),
                roundUp(percentile(values, 0.60)), notes, sources, null);
    }

    /** Remove valores fora de 1,5 × intervalo interquartil (só com 5+ amostras). */
    static List<Sample> withoutOutliers(List<Sample> samples) {
        if (samples.size() < 5) {
            return samples;
        }
        List<Integer> values = samples.stream().map(Sample::midpoint).sorted().toList();
        double q1 = percentile(values, 0.25);
        double q3 = percentile(values, 0.75);
        double iqr = q3 - q1;
        double low = q1 - 1.5 * iqr;
        double high = q3 + 1.5 * iqr;
        return samples.stream().filter(s -> s.midpoint() >= low && s.midpoint() <= high).toList();
    }

    /** Percentil com interpolação linear (lista ordenada). */
    static double percentile(List<Integer> sorted, double p) {
        if (sorted.size() == 1) {
            return sorted.get(0);
        }
        double rank = p * (sorted.size() - 1);
        int lower = (int) Math.floor(rank);
        int upper = (int) Math.ceil(rank);
        return sorted.get(lower) + (rank - lower) * (sorted.get(upper) - sorted.get(lower));
    }

    private static int round(double value) {
        return (int) (Math.round(value / 100.0) * 100);
    }

    private static int roundUp(double value) {
        return (int) (Math.ceil(value / 100.0) * 100);
    }

    static String brl(Integer value) {
        return value == null ? "?" : String.format(java.util.Locale.forLanguageTag("pt-BR"), "%,d", value);
    }

    private static String levelLabel(String seniority) {
        return switch (seniority) {
            case "INTERN" -> "Estágio";
            case "TRAINEE" -> "Trainee";
            case "JUNIOR" -> "Júnior";
            case "MID" -> "Pleno";
            case "SENIOR" -> "Sênior";
            case "STAFF" -> "Staff";
            case "PRINCIPAL" -> "Principal";
            default -> seniority;
        };
    }

    private static String trackLabel(String track) {
        try {
            return CareerTrack.valueOf(track).label();
        } catch (IllegalArgumentException | NullPointerException e) {
            return String.valueOf(track);
        }
    }
}
