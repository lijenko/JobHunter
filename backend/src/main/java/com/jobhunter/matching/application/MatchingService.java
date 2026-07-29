package com.jobhunter.matching.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Calcula o score de compatibilidade (0-100) conforme a fórmula da spec (seção 9).
 */
@Service
public class MatchingService {

    private final MatchProfileProperties profile;

    /** Bancos e fintechs recebem bônus — foco do perfil do usuário. */
    private static final Pattern BANK_FINTECH_PATTERN = Pattern.compile(
            "(?i)santander|ita[úu]|nubank|\\binter\\b|c6\\s?bank|btg|picpay|stone|pagbank|pagseguro"
                    + "|mercado\\s?pago|xp\\s?(inc)?\\b|bradesco|banco\\s?pan|neon|will\\s?bank|sicredi|sicoob"
                    + "|caixa|safra|original|banco\\s?do\\s?brasil|cielo|getnet|\\brede\\b|dock|creditas"
                    + "|celcoin|cloudwalk|pismo|matera|\\bb3\\b|serasa|fintech|banco");

    public MatchingService(MatchProfileProperties profile) {
        this.profile = profile;
    }

    public MatchResult score(Job job, Company company) {
        List<String> reasons = new ArrayList<>();
        int score = 0;

        String title = safe(job.getTitle());
        String description = safe(job.getDescription());
        String combined = title + " " + description;

        // Senioridade (peso 25) — estágio não é desejado
        Seniority seniority = job.getSeniority();
        if (seniority == Seniority.JUNIOR || seniority == Seniority.TRAINEE) {
            score += 25;
            reasons.add("+25 Senioridade compatível (" + seniority + ")");
        } else if (seniority == Seniority.UNKNOWN) {
            score += 10;
            reasons.add("+10 Senioridade não identificada");
        }

        // Cargo (peso 20)
        for (String role : profile.desiredRoles()) {
            if (containsIgnoreCase(title, role) ||
                    (job.getNormalizedTitle() != null && containsIgnoreCase(job.getNormalizedTitle(), role))) {
                score += 20;
                reasons.add("+20 Cargo compatível (" + role + ")");
                break;
            }
        }

        // Tecnologias (peso 25 total, 5 por tecnologia)
        int techScore = 0;
        List<String> matchedTechs = new ArrayList<>();
        for (String tech : profile.desiredTechnologies()) {
            if (containsWord(combined, tech)) {
                techScore += 5;
                matchedTechs.add(tech);
                if (techScore >= 25) break;
            }
        }
        if (techScore > 0) {
            score += techScore;
            reasons.add("+" + techScore + " Tecnologias: " + String.join(", ", matchedTechs));
        }

        // Localização (peso 10)
        String location = safe(job.getLocation());
        if (job.getWorkMode() == WorkMode.REMOTE || job.getWorkMode() == WorkMode.HYBRID) {
            score += 10;
            reasons.add("+10 Modelo de trabalho compatível (" + job.getWorkMode() + ")");
        } else {
            for (String loc : profile.desiredLocations()) {
                if (containsIgnoreCase(location, loc)) {
                    score += 10;
                    reasons.add("+10 Localização compatível (" + loc + ")");
                    break;
                }
            }
        }

        // Empresa prioritária (peso 5)
        if (company != null && company.getPriority() == 1) {
            score += 5;
            reasons.add("+5 Empresa prioritária (" + company.getName() + ")");
        }

        // Banco/fintech (peso 10) — foco do perfil
        if (company != null && BANK_FINTECH_PATTERN.matcher(company.getName()).find()) {
            score += 10;
            reasons.add("+10 Banco/Fintech (" + company.getName() + ")");
        }

        // Publicação recente (peso 5)
        Instant published = job.getPublishedAt() != null ? job.getPublishedAt() : job.getFirstSeenAt();
        if (published != null && Duration.between(published, Instant.now()).toHours() <= 48) {
            score += 5;
            reasons.add("+5 Publicada recentemente");
        }

        // Salário divulgado (peso 5)
        if (job.getSalaryInfo() != null && !job.getSalaryInfo().isBlank()) {
            score += 5;
            reasons.add("+5 Salário divulgado (" + job.getSalaryInfo() + ")");
        }

        // Penalidades — termos negativos considerando o título (regras de exceção da seção 8.6)
        for (String negative : profile.negativeKeywords()) {
            if (containsWord(title, negative)) {
                score -= 80;
                reasons.add("-80 Termo negativo no título: " + negative);
                break;
            }
        }
        if (seniority == Seniority.SENIOR) {
            score -= 80;
            reasons.add("-80 Vaga senior");
        } else if (seniority == Seniority.STAFF || seniority == Seniority.PRINCIPAL) {
            score -= 100;
            reasons.add("-100 Vaga staff/principal");
        } else if (seniority == Seniority.INTERN) {
            score -= 100;
            reasons.add("-100 Vaga de estágio (não desejada)");
        }

        int finalScore = Math.max(0, Math.min(100, score));
        return new MatchResult(finalScore, reasons);
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private boolean containsIgnoreCase(String text, String term) {
        return text.toLowerCase(Locale.ROOT).contains(term.toLowerCase(Locale.ROOT));
    }

    private boolean containsWord(String text, String term) {
        Pattern p = Pattern.compile("\\b" + Pattern.quote(term) + "\\b", Pattern.CASE_INSENSITIVE);
        return p.matcher(text).find();
    }

    public record MatchResult(int score, List<String> reasons) {
    }
}

