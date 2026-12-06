package com.jobhunter.matching.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import com.jobhunter.matching.domain.CareerTrack;
import com.jobhunter.matching.domain.OpportunityType;
import com.jobhunter.salary.application.SalaryParser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Score de compatibilidade multicritério (0-100), explicável e configurável.
 *
 * <p>Critérios e pesos padrão (job-hunter.matching.weights): técnica 30, carreira 25,
 * senioridade 15, remuneração 15, empresa 10, local/modelo 5. Cada critério vale de 0 a 1
 * e traz o detalhe e as evidências usadas. Informação ausente gera <b>incerteza</b> explícita
 * (valor neutro), nunca suposição. Penalidades (senior, estágio, termos negativos, área não-tech,
 * vaga exclusiva para grupo não elegível) são aplicadas depois.</p>
 */
@Service
public class MatchingService {

    public static final String SCORING_VERSION = "2.3";

    /** Sinais de tecnologia (texto normalizado, sem acentos). */
    private static final Pattern TECH_SIGNALS = Pattern.compile(
            "\\b(tecnologia|technology|software|sistemas|programacao|programming|developer"
                    + "|dados|cloud|devops|engenharia de software|computacao|computer science|ti"
                    + "|infraestrutura|ciberseguranca|cybersecurity)\\b");

    /** Programa de trainee estruturado (com ano ou "programa"). */
    private static final Pattern TRAINEE_PROGRAM = Pattern.compile(
            "(?i)(programa\\s+de\\s+trainee|trainee\\s+[\\p{L} ]{0,40}20\\d{2}|trainee\\s+program|graduate\\s+program)");

    private static final Pattern BANK_FINTECH_BIGTECH = Pattern.compile(
            "(?i)santander|ita[úu]|nubank|\\binter\\b|c6\\s?bank|btg|picpay|stone|pagbank|pagseguro"
                    + "|mercado\\s?(pago|livre|libre)|xp\\s?(inc)?\\b|bradesco|banco|neon|sicredi|sicoob|caixa|safra"
                    + "|cielo|getnet|creditas|cloudwalk|pismo|\\bb3\\b|serasa|fintech|google|microsoft|amazon|\\baws\\b"
                    + "|apple|\\bmeta\\b|ibm|oracle|\\bsap\\b|salesforce|ifood|totvs|accenture|thoughtworks|cisco|nvidia");

    private static final Pattern SP_REGION = Pattern.compile(
            "s[aã]o paulo|sao paulo|\\bsp\\b|barueri|osasco|alphaville|santo andr[eé]|s[aã]o bernardo|s[aã]o caetano"
                    + "|guarulhos|santana de parna[ií]ba|diadema|cotia|tabo[aã]o|mau[aá]|carapicu[ií]ba",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern BRAZIL = Pattern.compile(
            "brasil|brazil|\\bbr\\b|rio de janeiro|\\brj\\b|belo horizonte|\\bmg\\b|curitiba|\\bpr\\b|porto alegre"
                    + "|\\brs\\b|recife|florian[oó]polis|campinas|bras[ií]lia|\\bdf\\b|salvador|fortaleza|goi[aâ]nia"
                    + "|\\bsc\\b|\\bpe\\b|\\bba\\b|\\bce\\b|latam|am[eé]rica latina",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern FOREIGN = Pattern.compile(
            "united states|\\busa\\b|\\bus\\b|canada|m[eé]xico|argentina|chile|col[oô]mbia|portugal|spain|espanha"
                    + "|germany|alemanha|united kingdom|\\buk\\b|london|ireland|india|europe|emea|netherlands|poland",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern YEARS_REQUIRED = Pattern.compile(
            "(?i)(\\d{1,2})\\s*\\+?\\s*(anos|years)[^.\\n]{0,30}(experi[eê]ncia|experience)"
                    + "|experi[eê]ncia[^.\\n]{0,30}?(\\d{1,2})\\s*\\+?\\s*(anos|years)");
    private static final Pattern ENGLISH_REQUIRED = Pattern.compile(
            "(?i)ingl[eê]s\\s+(fluente|avan[cç]ado)|fluent\\s+english|advanced\\s+english|english\\s+(fluency|proficiency)"
                    + "|fluency\\s+in\\s+english");
    private static final Pattern ENGLISH_PROFILE = Pattern.compile(
            "(?i)ingl[eê]s\\s+(fluente|avan[cç]ado)|english\\s*[:\\-]?\\s*(fluent|advanced|c1|c2)|\\b(c1|c2)\\b");

    private final MatchProfileProvider profileProvider;
    private final ScoringWeights weights;

    /** Usado em testes e quando não há perfil salvo: perfil vem do application.yml, pesos padrão. */
    public MatchingService(MatchProfileProperties profile) {
        this(fixedProfile(MatchProfile.fromProperties(profile)), ScoringWeights.DEFAULT);
    }

    private static MatchProfileProvider fixedProfile(MatchProfile profile) {
        return new MatchProfileProvider() {
            @Override
            public MatchProfile current() {
                return profile;
            }

            @Override
            public MatchProfile forUser(java.util.UUID userId) {
                return profile;
            }
        };
    }

    @Autowired
    public MatchingService(MatchProfileProvider profileProvider, ScoringWeights weights) {
        this.profileProvider = profileProvider;
        this.weights = weights == null ? ScoringWeights.DEFAULT : weights;
    }

    public MatchProfile currentProfile() {
        return profileProvider.current();
    }

    public MatchResult score(Job job, Company company) {
        return score(job, company, profileProvider.current());
    }

    public MatchResult score(Job job, Company company, MatchProfile profile) {
        String title = safe(job.getTitle());
        String description = safe(job.getDescription());
        String combined = title + "\n" + description;
        String normalizedDescription = normalize(description);
        Seniority seniority = job.getSeniority() == null ? Seniority.UNKNOWN : job.getSeniority();

        List<String> positives = new ArrayList<>();
        List<String> risks = new ArrayList<>();
        List<String> uncertainties = new ArrayList<>();
        List<String> penalties = new ArrayList<>();

        boolean techInDescription = TECH_SIGNALS.matcher(normalizedDescription).find()
                || !TechCatalog.detect(description).isEmpty();
        String nonTechTerm = firstWord(title, profile.nonTechKeywords());
        CareerClassifier.Classification cls = CareerClassifier.classify(title, description);
        CareerTrack track = cls.track();
        // O título define a vaga: termo não-tech no título só é perdoado se o PRÓPRIO título indicar tecnologia
        // (a descrição de uma obra pode citar "software"/AutoCAD sem a vaga ser de tecnologia).
        boolean titleDefinesTech = !cls.inferredFromDescription() && track.isTech();
        if (nonTechTerm != null && (!titleDefinesTech || (!techInDescription && !isStrongTechTrack(track)))) {
            track = CareerTrack.NON_TECH;
        }

        // Leitura da IA (se houver, para o conteúdo atual da vaga): corrige área, nível e engenharia × suporte
        com.jobhunter.ai.domain.JobInsight ai = job.insight();
        OpportunityType opportunityType = cls.opportunityType();
        if (ai != null) {
            List<String> aiNotes = new ArrayList<>();
            CareerTrack aiTrack = ai.track();
            boolean ruleTrackIsGeneric = !isStrongTechTrack(track) || cls.inferredFromDescription();
            if (aiTrack == CareerTrack.NON_TECH && track != CareerTrack.NON_TECH) {
                track = CareerTrack.NON_TECH;
                aiNotes.add("fora de tecnologia");
            } else if (aiTrack != CareerTrack.NON_TECH && aiTrack != track
                    && (ruleTrackIsGeneric || "IT_SUPPORT".equals(ai.roleArea()))) {
                track = aiTrack;
                aiNotes.add("trilha " + aiTrack.label());
            }
            OpportunityType aiType = ai.opportunityType();
            if (aiType != null && aiType != opportunityType) {
                opportunityType = aiType;
                aiNotes.add(aiType == OpportunityType.OPERATIONAL ? "trabalho operacional/suporte"
                        : aiType == OpportunityType.ENGINEERING ? "trabalho de engenharia" : "trabalho misto");
            }
            Seniority aiSeniority = ai.effectiveSeniority(seniority);
            if (aiSeniority != seniority) {
                aiNotes.add("nível " + aiSeniority);
                seniority = aiSeniority;
            }
            if (!aiNotes.isEmpty()) {
                uncertainties.add("Classificação ajustada pela leitura da IA: " + String.join(", ", aiNotes));
            }
        }

        // 1. Compatibilidade técnica
        TechnicalEval tech = technical(combined, description, seniority, track, profile, uncertainties, ai);

        // 2. Alinhamento de carreira (trilha DevSecOps)
        double boost = track.isTech() && track.alignment() >= 0.35 ? cls.devsecopsBoost() : 0;
        double careerValue = track.alignment() + boost;
        boolean structuredProgram = TRAINEE_PROGRAM.matcher(title).find();
        if (seniority == Seniority.TRAINEE && track != CareerTrack.NON_TECH) {
            if (techInDescription || TECH_SIGNALS.matcher(normalize(title)).find()) {
                careerValue = Math.max(careerValue, 0.75);
            } else if (structuredProgram) {
                careerValue = Math.max(careerValue, 0.6);
                uncertainties.add("Programa de trainee sem área de atuação informada");
            }
        }
        boolean operational = opportunityType == OpportunityType.OPERATIONAL;
        if (operational) {
            careerValue *= 0.5;
            risks.add("Vaga predominantemente operacional (" + (cls.operationalSignals().isEmpty()
                    ? "leitura da IA" : labels(cls.operationalSignals()))
                    + "): risco de desvio da trajetória de engenharia");
        }
        if (cls.inferredFromDescription() && track != CareerTrack.TECH_PROGRAM) {
            uncertainties.add("Trilha inferida pela descrição (título genérico)");
        }
        careerValue = clamp(careerValue);
        int devsecopsScore = track == CareerTrack.NON_TECH ? 0
                : (int) Math.round(100 * clamp(track.alignment() + boost) * (operational ? 0.5 : 1));
        List<String> careerEvidence = cls.devsecopsSignals().stream()
                .map(s -> s.label() + ": " + s.evidence()).toList();
        if (track.alignment() >= 0.85) {
            positives.add("Trilha " + track.label() + " diretamente alinhada ao objetivo DevSecOps");
        } else if (track.alignment() >= 0.65 && !cls.devsecopsSignals().isEmpty()) {
            positives.add("Trilha " + track.label() + " com contato com " + labels(cls.devsecopsSignals()));
        }
        if (opportunityType == OpportunityType.ENGINEERING) {
            positives.add("Oportunidade de engenharia (" + (cls.engineeringSignals().isEmpty()
                    ? "leitura da IA" : labels(cls.engineeringSignals())) + ")");
        }

        // 3. Senioridade
        double seniorityValue;
        String seniorityDetail;
        switch (seniority) {
            case JUNIOR, TRAINEE -> {
                seniorityValue = 1.0;
                seniorityDetail = "Nível compatível (" + seniority + ")";
            }
            case MID -> {
                seniorityValue = 0.4 + 0.4 * tech.value;
                seniorityDetail = "Pleno: compatível somente se os requisitos baterem com o perfil";
                risks.add("Vaga pleno: confirme se os requisitos são compatíveis com sua experiência");
            }
            case UNKNOWN -> {
                seniorityValue = 0.6;
                seniorityDetail = "Senioridade não informada";
                uncertainties.add("Senioridade não identificada");
            }
            default -> {
                seniorityValue = 0;
                seniorityDetail = "Nível incompatível (" + seniority + ")";
            }
        }
        Integer yearsRequired = yearsRequired(description);
        if (ai != null && ai.minYearsExperience() != null
                && (yearsRequired == null || ai.minYearsExperience() > yearsRequired)) {
            yearsRequired = ai.minYearsExperience();
        }
        if (yearsRequired != null && yearsRequired >= 3 && seniorityValue > 0) {
            seniorityValue *= 0.6;
            risks.add("Exige " + yearsRequired + "+ anos de experiência");
        }
        if (ENGLISH_REQUIRED.matcher(combined).find()
                && (profile.languages() == null || !ENGLISH_PROFILE.matcher(profile.languages()).find())) {
            risks.add("Exige inglês avançado/fluente: verifique se atende");
        }

        // 4. Remuneração e benefícios
        SalaryParser.ParsedSalary salary = job.getSalaryMin() != null
                ? new SalaryParser.ParsedSalary(job.getSalaryMin(), job.getSalaryMax(), SalaryParser.contractType(combined))
                : SalaryParser.parse(job.getSalaryInfo(), combined);
        double compValue;
        String compDetail;
        if (salary.hasValue()) {
            int mid = salary.midpoint();
            if (profile.minSalary() != null && profile.minSalary() > 0) {
                compValue = mid >= profile.minSalary() ? 1.0 : 0.4 + 0.6 * ((double) mid / profile.minSalary());
                compDetail = "Salário divulgado (" + job.getSalaryInfo() + ") vs pretensão mínima R$ " + profile.minSalary();
                if (mid < profile.minSalary()) {
                    risks.add("Salário divulgado abaixo da sua pretensão mínima");
                }
            } else {
                compValue = 0.8;
                compDetail = "Salário divulgado (" + job.getSalaryInfo() + ")";
            }
            positives.add("Salário divulgado: " + job.getSalaryInfo());
        } else if (job.getSalaryInfo() != null && !job.getSalaryInfo().isBlank()) {
            compValue = 0.6;
            compDetail = "Salário citado, mas sem valor interpretável";
        } else {
            compValue = 0.4;
            compDetail = "Salário não informado";
            uncertainties.add("Salário não informado");
        }
        if (job.getBenefits() != null && !job.getBenefits().isBlank()) {
            compValue = clamp(compValue + 0.1);
            compDetail += "; benefícios: " + job.getBenefits();
        }

        // 5. Empresa
        double companyValue;
        String companyDetail;
        if (company == null) {
            companyValue = 0.4;
            companyDetail = "Empresa não identificada";
        } else if (company.getPriority() == 1) {
            companyValue = 1.0;
            companyDetail = "Empresa prioridade alta (" + companyLabel(company) + ")";
            positives.add("Empresa prioridade alta: " + company.getName());
        } else if (company.getPriority() == 2) {
            companyValue = 0.8;
            companyDetail = "Empresa prioridade média (" + companyLabel(company) + ")";
            positives.add("Empresa prioridade média: " + company.getName());
        } else if (BANK_FINTECH_BIGTECH.matcher(company.getName()).find()) {
            companyValue = 0.7;
            companyDetail = "Banco/fintech/big tech (" + company.getName() + ")";
        } else {
            companyValue = 0.4;
            companyDetail = company.getName();
        }

        // 6. Modelo de trabalho e localização
        LocationEval location = location(job, profile, uncertainties);

        List<Criterion> criteria = List.of(
                criterion("technical", "Compatibilidade técnica", weights.technical(), tech.value, tech.detail, tech.evidence),
                criterion("career", "Alinhamento de carreira (DevSecOps)", weights.career(), careerValue,
                        "Trilha: " + track.label() + (boost > 0 ? " + sinais " + labels(cls.devsecopsSignals()) : "")
                                + (operational ? " (operacional, valor reduzido)" : ""), careerEvidence),
                criterion("seniority", "Senioridade", weights.seniority(), seniorityValue, seniorityDetail, List.of()),
                criterion("compensation", "Remuneração e benefícios", weights.compensation(), compValue, compDetail, List.of()),
                criterion("company", "Empresa e crescimento", weights.company(), companyValue, companyDetail, List.of()),
                criterion("location", "Modelo de trabalho e localização", weights.location(), location.value,
                        location.detail, List.of()));

        double total = criteria.stream().mapToDouble(Criterion::points).sum();

        // Penalidades
        String negative = firstWord(title, profile.negativeKeywords());
        if (negative != null) {
            total -= 80;
            penalties.add("-80 Termo negativo no título: " + negative);
        }
        if (nonTechTerm != null) {
            if (track == CareerTrack.NON_TECH) {
                total -= 70;
                penalties.add("-70 Área não-tech no título: " + nonTechTerm);
            } else {
                total -= 15;
                penalties.add("-15 Termo de área não-tech no título (" + nonTechTerm + "), mas a vaga cita tecnologia");
            }
        }
        if (seniority == Seniority.SENIOR) {
            total -= 80;
            penalties.add("-80 Vaga senior");
        } else if (seniority == Seniority.STAFF || seniority == Seniority.PRINCIPAL) {
            total -= 100;
            penalties.add("-100 Vaga staff/principal");
        } else if (seniority == Seniority.INTERN) {
            total -= 100;
            penalties.add("-100 Vaga de estágio (não desejada)");
        }
        if (ai != null && ai.programType() == com.jobhunter.ai.domain.JobInsight.ProgramType.RESEARCH_GRANT) {
            total -= 40;
            penalties.add("-40 Bolsa de pesquisa acadêmica (leitura da IA): exige vínculo de mestrado/doutorado");
        }
        if (ai != null && track == CareerTrack.NON_TECH && nonTechTerm == null) {
            total -= 60;
            penalties.add("-60 Fora de tecnologia (leitura da IA)");
        }
        // Vaga afirmativa: o score continua medindo compatibilidade; quem decide se o usuário é elegível
        // (e se a vaga aparece) são as configurações dele, no filtro de preferências.
        java.util.Set<com.jobhunter.matching.domain.AffirmativeGroup> affirmative = java.util.EnumSet.noneOf(
                com.jobhunter.matching.domain.AffirmativeGroup.class);
        affirmative.addAll(AffirmativeActionFilter.detect(title, description));
        if (ai != null) {
            affirmative.addAll(ai.affirmativeTarget());
        }
        if (!affirmative.isEmpty()) {
            risks.add("Vaga afirmativa/exclusiva para: " + affirmative.stream()
                    .map(com.jobhunter.matching.domain.AffirmativeGroup::label)
                    .collect(java.util.stream.Collectors.joining(", ")));
        }

        int finalScore = (int) Math.round(Math.max(0, Math.min(100, total)));
        risks.addAll(location.risks);

        List<String> reasons = new ArrayList<>();
        for (Criterion c : criteria) {
            reasons.add(c.label() + ": " + c.points() + "/" + Math.round(c.weight()) + " — " + c.detail());
        }
        reasons.addAll(penalties);

        String classification = classification(finalScore);
        String summary = summary(finalScore, classification, track, devsecopsScore, tech, seniority, positives, risks,
                uncertainties, penalties);

        return new MatchResult(finalScore, reasons, classification, summary, criteria,
                tech.matched, tech.missing, tech.transferable, tech.detected,
                positives, risks, uncertainties, penalties,
                track.name(), track.label(), opportunityType.name(), devsecopsScore);
    }

    private static boolean isStrongTechTrack(CareerTrack track) {
        return track.isTech() && track != CareerTrack.OTHER_TECH && track != CareerTrack.TECH_PROGRAM;
    }

    private TechnicalEval technical(String combined, String description, Seniority seniority, CareerTrack track,
                                    MatchProfile profile, List<String> uncertainties, com.jobhunter.ai.domain.JobInsight ai) {
        Map<String, MatchProfile.ProfileSkill> byCanonical = new LinkedHashMap<>();
        List<MatchProfile.ProfileSkill> custom = new ArrayList<>();
        for (MatchProfile.ProfileSkill skill : profile.skills()) {
            TechCatalog.canonicalize(skill.name()).ifPresentOrElse(
                    canonical -> byCanonical.merge(canonical, skill, (a, b) -> a.weight() >= b.weight() ? a : b),
                    () -> custom.add(skill));
        }

        List<TechCatalog.Mention> mentions = TechCatalog.detect(combined);
        List<String> detected = new ArrayList<>();
        List<String> matched = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        List<String> transferable = new ArrayList<>();
        List<String> evidence = new ArrayList<>();
        double weightedCatalog = 0;
        for (TechCatalog.Mention mention : mentions) {
            detected.add(mention.technology());
            MatchProfile.ProfileSkill skill = byCanonical.get(mention.technology());
            if (skill != null) {
                weightedCatalog += skill.weight();
                matched.add(mention.technology() + (skill.weight() < 1 ? " (" + proficiencyLabel(skill) + ")" : ""));
                evidence.add(mention.technology() + ": " + mention.evidence());
            } else {
                missing.add(mention.technology());
                List<String> from = TechCatalog.transferableFrom(mention.technology()).stream()
                        .filter(byCanonical::containsKey).toList();
                if (!from.isEmpty()) {
                    transferable.add(mention.technology() + " (experiência parcialmente transferível de "
                            + String.join(", ", from) + ")");
                }
            }
        }
        double weightedCustom = 0;
        int customMatched = 0;
        for (MatchProfile.ProfileSkill skill : custom) {
            Matcher m = Pattern.compile("(?<![\\w])" + Pattern.quote(skill.name()) + "(?![\\w])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(combined);
            if (m.find()) {
                weightedCustom += skill.weight();
                customMatched++;
                matched.add(skill.name());
                evidence.add(skill.name() + ": " + TechCatalog.snippet(combined, m.start(), m.end()));
            }
        }

        double value;
        String detail;
        if (mentions.isEmpty() && weightedCustom == 0) {
            if (description.length() < 200) {
                value = 0.5;
                uncertainties.add("Descrição ausente ou curta: compatibilidade técnica incerta");
                detail = "Sem descrição técnica suficiente para avaliar";
            } else {
                value = 0.4;
                uncertainties.add("Nenhuma tecnologia identificada na descrição");
                detail = "Nenhuma tecnologia conhecida citada";
            }
        } else {
            double ratio = mentions.isEmpty() ? 1.0 : Math.min(1.0, weightedCatalog / mentions.size());
            double coverage = Math.min(1.0, (weightedCatalog + weightedCustom) / 4.0);
            value = 0.5 * ratio + 0.5 * coverage;
            detail = "Atende " + matched.size() + " de " + (mentions.size() + customMatched)
                    + " tecnologias identificadas"
                    + (matched.isEmpty() ? "" : " (" + String.join(", ", matched.stream().limit(8).toList()) + ")")
                    + (missing.isEmpty() ? "" : "; ausentes: " + String.join(", ", missing.stream().limit(8).toList()));
        }
        if (seniority == Seniority.TRAINEE && track != CareerTrack.NON_TECH) {
            value = Math.max(value, 0.6);
        }
        if (ai != null && !ai.requiredSkills().isEmpty()) {
            // Requisitos lidos pela IA: obrigatórios pesam mais que diferenciais; combina com o catálogo
            RequirementFit required = requirementFit(ai.requiredSkills(), byCanonical, custom, transferable);
            RequirementFit nice = requirementFit(ai.niceToHaveSkills(), byCanonical, custom, transferable);
            double aiValue = nice.total() == 0 ? required.ratio() : 0.75 * required.ratio() + 0.25 * nice.ratio();
            value = 0.6 * aiValue + 0.4 * value;
            for (String gap : required.missing()) {
                String label = gap + " (obrigatório)";
                if (missing.stream().noneMatch(m -> m.equalsIgnoreCase(gap))) {
                    missing.add(label);
                }
            }
            for (String hit : required.matched()) {
                if (matched.stream().noneMatch(m -> m.toLowerCase(Locale.ROOT).startsWith(hit.toLowerCase(Locale.ROOT)))) {
                    matched.add(hit);
                }
            }
            detail = "Requisitos obrigatórios (leitura da IA): atende " + required.matched().size() + " de "
                    + required.total()
                    + (required.missing().isEmpty() ? "" : "; faltam " + String.join(", ", required.missing().stream().limit(6).toList()))
                    + (nice.total() == 0 ? "" : "; diferenciais: " + nice.matched().size() + " de " + nice.total())
                    + ". " + detail;
        }
        return new TechnicalEval(clamp(value), detail, evidence, matched, missing, transferable, detected);
    }

    private record RequirementFit(int total, double ratio, List<String> matched, List<String> missing) {
    }

    /** Quanto do conjunto de requisitos o perfil cobre (pelo nível de domínio de cada skill). */
    private static RequirementFit requirementFit(List<String> requirements, Map<String, MatchProfile.ProfileSkill> byCanonical,
                                                 List<MatchProfile.ProfileSkill> custom, List<String> transferable) {
        List<String> matched = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        double weight = 0;
        for (String requirement : requirements) {
            String canonical = TechCatalog.canonicalize(requirement).orElse(null);
            MatchProfile.ProfileSkill skill = canonical != null ? byCanonical.get(canonical) : null;
            if (skill == null) {
                skill = custom.stream().filter(s -> s.name().equalsIgnoreCase(requirement.trim())).findFirst().orElse(null);
            }
            if (skill != null) {
                weight += skill.weight();
                matched.add(canonical != null ? canonical : requirement);
            } else {
                missing.add(canonical != null ? canonical : requirement);
                if (canonical != null) {
                    List<String> from = TechCatalog.transferableFrom(canonical).stream().filter(byCanonical::containsKey).toList();
                    if (!from.isEmpty() && transferable.stream().noneMatch(t -> t.startsWith(canonical + " "))) {
                        transferable.add(canonical + " (experiência parcialmente transferível de " + String.join(", ", from) + ")");
                    }
                }
            }
        }
        int total = requirements.size();
        return new RequirementFit(total, total == 0 ? 0 : Math.min(1.0, weight / total), matched, missing);
    }

    private LocationEval location(Job job, MatchProfile profile, List<String> uncertainties) {
        String location = safe(job.getLocation());
        WorkMode mode = job.getWorkMode() == null ? WorkMode.UNKNOWN : job.getWorkMode();
        boolean preferred = SP_REGION.matcher(location).find()
                || profile.desiredLocations().stream()
                .filter(l -> !l.isBlank() && !BRAZIL.matcher(l).matches())
                .anyMatch(l -> location.toLowerCase(Locale.ROOT).contains(l.toLowerCase(Locale.ROOT)));
        boolean foreign = !location.isBlank() && FOREIGN.matcher(location).find() && !BRAZIL.matcher(location).find();
        boolean brazil = BRAZIL.matcher(location).find() || preferred;
        List<String> risks = new ArrayList<>();

        double value;
        String detail;
        if (foreign) {
            value = mode == WorkMode.REMOTE ? (profile.acceptInternational() ? 0.7 : 0.3)
                    : (profile.acceptInternational() ? 0.5 : 0.1);
            detail = "Vaga no exterior (" + location + ")";
            if (!profile.acceptInternational()) {
                risks.add("Vaga no exterior: confirme se aceita contratação internacional");
            }
        } else if (mode == WorkMode.REMOTE) {
            value = 1.0;
            detail = "Remoto";
        } else if (preferred) {
            value = switch (mode) {
                case HYBRID -> 1.0;
                case ONSITE -> 0.85;
                default -> 0.8;
            };
            detail = mode + " em região preferida (" + location + ")";
        } else if (brazil && location.replaceAll("(?i)brasil|brazil|[,\\-\\s]", "").isEmpty()) {
            value = 0.5;
            detail = mode + " no Brasil (cidade não informada)";
            uncertainties.add("Cidade da vaga não informada");
        } else if (brazil) {
            value = mode == WorkMode.HYBRID ? 0.4 : mode == WorkMode.ONSITE ? 0.3 : 0.4;
            detail = mode + " fora da região preferida (" + location + ")";
            if (mode == WorkMode.ONSITE || mode == WorkMode.HYBRID) {
                risks.add("Exige presença fora da sua região preferida (" + location + ")");
            }
        } else {
            value = 0.5;
            detail = location.isBlank() ? "Local não informado" : "Local: " + location;
            if (location.isBlank()) {
                uncertainties.add("Local de trabalho não informado");
            }
        }
        if (mode == WorkMode.UNKNOWN && !foreign) {
            uncertainties.add("Modelo de trabalho não identificado");
        }
        return new LocationEval(value, detail, risks);
    }

    private static String summary(int score, String classification, CareerTrack track, int devsecopsScore,
                                  TechnicalEval tech, Seniority seniority, List<String> positives, List<String> risks,
                                  List<String> uncertainties, List<String> penalties) {
        StringBuilder sb = new StringBuilder();
        sb.append(classification).append(" (").append(score).append("/100). ");
        sb.append("Trilha ").append(track.label()).append(", alinhamento DevSecOps ").append(devsecopsScore).append("/100. ");
        if (!tech.detected.isEmpty()) {
            sb.append("Atende ").append(tech.matched.size()).append(" de ").append(tech.detected.size())
                    .append(" tecnologias identificadas");
            if (!tech.missing.isEmpty()) {
                sb.append("; faltam ").append(String.join(", ", tech.missing.stream().limit(5).toList()));
            }
            sb.append(". ");
        }
        sb.append("Nível: ").append(seniority).append(". ");
        if (!penalties.isEmpty()) {
            sb.append("Penalidades: ").append(String.join("; ", penalties)).append(". ");
        }
        List<String> attention = new ArrayList<>(risks);
        attention.addAll(uncertainties);
        if (!attention.isEmpty()) {
            sb.append("Atenção: ").append(String.join("; ", attention.stream().limit(3).toList())).append(".");
        } else if (!positives.isEmpty()) {
            sb.append(positives.get(0)).append(".");
        }
        return sb.toString().trim();
    }

    /**
     * Mesma avaliação com um ajuste do usuário (ex.: aprendido com o feedback dele): nota limitada a 0–100 e o
     * motivo registrado (positivo nos pontos positivos, negativo nas penalidades).
     */
    public static MatchResult adjusted(MatchResult r, int delta, List<String> notes) {
        if (delta == 0) {
            return r;
        }
        int score = Math.max(0, Math.min(100, r.score() + delta));
        List<String> reasons = new ArrayList<>(r.reasons());
        reasons.addAll(notes);
        List<String> positives = new ArrayList<>(r.positives());
        List<String> penalties = new ArrayList<>(r.penalties());
        (delta > 0 ? positives : penalties).addAll(notes);
        return new MatchResult(score, reasons, classification(score), r.summary(), r.criteria(), r.matchedSkills(),
                r.missingSkills(), r.transferableSkills(), r.detectedTechnologies(), positives, r.risks(),
                r.uncertainties(), penalties, r.careerTrack(), r.careerTrackLabel(), r.opportunityType(),
                r.devsecopsScore());
    }

    public static String classification(int score) {
        if (score >= 90) return "Excelente oportunidade";
        if (score >= 75) return "Alta prioridade";
        if (score >= 60) return "Boa oportunidade";
        if (score >= 40) return "Oportunidade secundária";
        return "Baixa compatibilidade";
    }

    private Criterion criterion(String key, String label, int rawWeight, double value, String detail, List<String> evidence) {
        double weight = weights.points(rawWeight);
        return new Criterion(key, label, weight, clamp(value), (int) Math.round(weight * clamp(value)), detail, evidence);
    }

    private static Integer yearsRequired(String description) {
        Matcher m = YEARS_REQUIRED.matcher(description);
        Integer max = null;
        while (m.find()) {
            String g = m.group(1) != null ? m.group(1) : m.group(4);
            try {
                int years = Integer.parseInt(g);
                if (years <= 20 && (max == null || years > max)) max = years;
            } catch (NumberFormatException ignored) {
                // não numérico
            }
        }
        return max;
    }

    private static String proficiencyLabel(MatchProfile.ProfileSkill skill) {
        return switch (skill.proficiency() == null ? "" : skill.proficiency()) {
            case "FAMILIAR" -> "familiaridade";
            case "LEARNING" -> "em estudo";
            default -> "parcial";
        };
    }

    private static String labels(List<CareerClassifier.Signal> signals) {
        return String.join(", ", signals.stream().map(CareerClassifier.Signal::label).toList());
    }

    private static String firstWord(String text, List<String> terms) {
        for (String term : terms) {
            if (term == null || term.isBlank()) continue;
            Pattern p = Pattern.compile("(?<![\\p{L}\\d])" + Pattern.quote(term) + "(?![\\p{L}\\d])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            if (p.matcher(text).find()) return term;
        }
        return null;
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }

    /** "Itaú Unibanco · grande porte · Banco" (porte e segmento do catálogo de empresas-alvo, quando houver). */
    private static String companyLabel(Company company) {
        StringBuilder sb = new StringBuilder(company.getName());
        if (company.getSizeTier() != null) {
            sb.append(" · ").append("GRANDE".equals(company.getSizeTier()) ? "grande porte"
                    : "MEDIO".equals(company.getSizeTier()) ? "médio porte" : company.getSizeTier());
        }
        if (company.getSegment() != null && !company.getSegment().isBlank()) {
            sb.append(" · ").append(company.getSegment());
        }
        return sb.toString();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    private record TechnicalEval(double value, String detail, List<String> evidence, List<String> matched,
                                 List<String> missing, List<String> transferable, List<String> detected) {
    }

    private record LocationEval(double value, String detail, List<String> risks) {
    }

    /** Critério do score: peso em pontos, valor 0-1, pontos obtidos, detalhe e evidências da vaga. */
    public record Criterion(String key, String label, double weight, double value, int points, String detail,
                            List<String> evidence) {
    }

    public record MatchResult(
            int score,
            List<String> reasons,
            String classification,
            String summary,
            List<Criterion> criteria,
            List<String> matchedSkills,
            List<String> missingSkills,
            List<String> transferableSkills,
            List<String> detectedTechnologies,
            List<String> positives,
            List<String> risks,
            List<String> uncertainties,
            List<String> penalties,
            String careerTrack,
            String careerTrackLabel,
            String opportunityType,
            int devsecopsScore
    ) {
    }
}
