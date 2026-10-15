package com.jobhunter.matching.application;

import com.jobhunter.matching.domain.CareerTrack;
import com.jobhunter.matching.domain.OpportunityType;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Classifica a trilha profissional da vaga (pelo título e, se genérico, pela descrição),
 * mede sinais de DevSecOps na descrição (CI/CD, IaC, containers, observabilidade, segurança)
 * e diferencia oportunidades de engenharia de oportunidades operacionais.
 * Todos os padrões são aplicados a texto sem acentos e em minúsculas.
 */
public final class CareerClassifier {

    public record Signal(String label, String evidence) {
    }

    public record Classification(
            CareerTrack track,
            boolean inferredFromDescription,
            List<Signal> devsecopsSignals,
            OpportunityType opportunityType,
            List<Signal> operationalSignals,
            List<Signal> engineeringSignals
    ) {
        /** Bônus (0-0.2) por sinais de DevSecOps na descrição; segurança vale em dobro. */
        public double devsecopsBoost() {
            double boost = 0;
            for (Signal s : devsecopsSignals) {
                boost += s.label().equals("Segurança") ? 0.08 : 0.04;
            }
            return Math.min(0.2, boost);
        }
    }

    private static final Map<CareerTrack, Pattern> TITLE_TRACKS = new LinkedHashMap<>();
    private static final Map<String, Pattern> DEVSECOPS_SIGNALS = new LinkedHashMap<>();
    private static final Map<String, Pattern> OPERATIONAL = new LinkedHashMap<>();
    private static final Map<String, Pattern> ENGINEERING = new LinkedHashMap<>();
    /** Trilhas em que "suporte" no título não torna a vaga operacional (ex.: SRE de suporte à produção). */
    private static final java.util.Set<CareerTrack> ENGINEERING_TRACKS = java.util.EnumSet.of(
            CareerTrack.DEVSECOPS, CareerTrack.APPSEC, CareerTrack.SRE, CareerTrack.PLATFORM, CareerTrack.DEVOPS);

    static {
        TITLE_TRACKS.put(CareerTrack.DEVSECOPS, p("devsecops|dev sec ops"));
        TITLE_TRACKS.put(CareerTrack.APPSEC, p("appsec|application security|product security|seguranca de aplicac"
                + "|security engineer|engenheir\\w*(\\(a\\))? de seguranca|cyber ?security|ciberseguranca"
                + "|seguranca da informacao|cloud security|security analyst|analista de seguranca|pentest"
                + "|\\bsecurity\\b|\\bseguranca cibernetica"));
        TITLE_TRACKS.put(CareerTrack.SRE, p("site reliability|\\bsre\\b|production engineer|reliability engineer"
                + "|engenharia de confiabilidade"));
        TITLE_TRACKS.put(CareerTrack.PLATFORM, p("platform engineer|engenharia de plataforma"
                + "|engenheir\\w*(\\(a\\))? de plataforma|\\bplatform\\b"));
        TITLE_TRACKS.put(CareerTrack.DEVOPS, p("devops|dev ops|build engineer|release engineer"));
        TITLE_TRACKS.put(CareerTrack.CLOUD, p("\\bcloud\\b|\\bnuvem\\b"));
        TITLE_TRACKS.put(CareerTrack.INFRASTRUCTURE, p("infraestrutura|infrastructure|\\bit engineer\\b|sysadmin"
                + "|administrador(a)? de (sistemas|redes)|analista de redes|network engineer|engenheir\\w* de redes"
                + "|\\bsuporte\\b|support engineer|support analyst|help ?desk|service ?desk|analista de ti\\b"
                + "|tecnico(a)? de ti\\b|\\bnoc\\b"));
        TITLE_TRACKS.put(CareerTrack.QA, p("\\bqa\\b|quality assurance|\\bquality\\b|qualidade de software|sdet"
                + "|\\btest(e|es|ing|er|ers)?\\b|automacao de testes"));
        TITLE_TRACKS.put(CareerTrack.DATA, p("\\bdata\\b|\\bdados\\b|analytics|\\bbi\\b|machine learning|\\bml\\b"
                + "|\\bai\\b|\\bia\\b|gen ?ai|cientista|scientist"));
        TITLE_TRACKS.put(CareerTrack.BACKEND, p("back.?end|java developer|desenvolvedor(a)? java|java engineer"
                + "|engenheir\\w*(\\(a\\))? java|api developer|\\bjava\\b"));
        TITLE_TRACKS.put(CareerTrack.SOFTWARE, p("software|desenvolvedor|desenvolvedora|developer|programador"
                + "|full.?stack|front.?end|analista de sistemas|analista desenvolvedor|analista de desenvolvimento"
                + "|analista de programacao|\\bsde\\b|\\bswe\\b|engenharia de software|mobile|android|\\bios\\b"
                + "|pessoa desenvolvedora"));
        TITLE_TRACKS.put(CareerTrack.OTHER_TECH, p("tecnologia|technology|\\bti\\b|\\bit\\b|sistemas|systems|digital"
                + "|\\btech\\b|computacao|computer"));

        DEVSECOPS_SIGNALS.put("CI/CD", p("ci ?/ ?cd|\\bpipelines?\\b|integracao continua|entrega continua"
                + "|github actions|gitlab|jenkins|argo ?cd|azure devops"));
        DEVSECOPS_SIGNALS.put("Infraestrutura como código", p("terraform|ansible|infraestrutura como codigo"
                + "|infrastructure as code|\\biac\\b|cloudformation|pulumi"));
        DEVSECOPS_SIGNALS.put("Containers/Kubernetes", p("kubernetes|\\bk8s\\b|docker|openshift|\\bhelm\\b|containers?"));
        DEVSECOPS_SIGNALS.put("Observabilidade", p("observabilidade|observability|prometheus|grafana|datadog"
                + "|opentelemetry|\\bslos?\\b|\\bslis?\\b"));
        DEVSECOPS_SIGNALS.put("Cloud", p("\\baws\\b|\\bazure\\b|\\bgcp\\b|google cloud|\\bcloud\\b|\\bnuvem\\b"));
        DEVSECOPS_SIGNALS.put("Segurança", p("owasp|\\bsast\\b|\\bdast\\b|vulnerabilidade|vulnerabilit|devsecops|appsec"
                + "|seguranca da informacao|seguranca de aplicac|application security|\\biam\\b|threat model"
                + "|pentest|iso ?27001|secrets? management|hardening"));

        OPERATIONAL.put("Suporte N1/N2", p("suporte (tecnico )?n[12]\\b|\\bn1\\b|\\bn2\\b|primeiro nivel|segundo nivel"));
        OPERATIONAL.put("Help/Service desk", p("help ?desk|service ?desk"));
        OPERATIONAL.put("Atendimento a usuários", p("atendimento (ao|aos|a|as) (usuario|cliente)s?|atender (os )?usuarios"));
        OPERATIONAL.put("Chamados/tickets", p("abertura de chamados|atendimento de chamados|\\bchamados\\b|tickets"));
        OPERATIONAL.put("Plantão/escala", p("plantao|plantoes|escala 12x36|\\b24x7\\b|\\b24/7\\b|regime de escala"));
        OPERATIONAL.put("Rotinas operacionais", p("rotinas operacionais|execucao de procedimentos|procedimentos operacionais"
                + "|operacao assistida|monitoramento de alertas|executar rotinas"));
        OPERATIONAL.put("Manutenção de equipamentos", p("manutencao de (computadores|equipamentos|impressoras)"
                + "|instalacao de equipamentos|formatacao|troca de (pecas|equipamentos)"));

        ENGINEERING.put("Desenvolvimento", p("desenvolv|programacao|codigo|\\bcode\\b|coding"));
        ENGINEERING.put("Automação", p("automatiz|automacao|automation|scripts?"));
        ENGINEERING.put("Arquitetura/design", p("arquitetura|architecture|system design|design de sistemas|escalabilidade"
                + "|scalab"));
        ENGINEERING.put("Infraestrutura como código", p("terraform|ansible|infraestrutura como codigo|infrastructure as code"));
        ENGINEERING.put("Pipelines CI/CD", p("ci ?/ ?cd|\\bpipelines?\\b|integracao continua|github actions"));
        ENGINEERING.put("Observabilidade", p("observabilidade|observability|prometheus|grafana"));
        ENGINEERING.put("APIs/microsserviços", p("\\bapis?\\b|micro-?servic|microsservic"));
        ENGINEERING.put("Boas práticas", p("code review|testes automatizados|clean code|refator|\\btdd\\b"));
    }

    private static final Pattern GENERIC_PROGRAM = p("\\b(trainee|graduate|early[\\s-]?careers?|new[\\s-]?grad\\w*|programa)\\b");
    /** Cargo de suporte/atendimento no título: a vaga é operacional salvo se a engenharia dominar a descrição. */
    private static final Pattern OPERATIONAL_TITLE = p("\\bsuporte\\b|\\bsupport\\b|help ?desk|service ?desk|\\bn[123]\\b"
            + "|field service|tecnico(a)? de (ti|informatica|suporte|campo)|\\bnoc\\b|\\batendimento\\b");

    private CareerClassifier() {
    }

    public static Classification classify(String title, String description) {
        String t = normalize(title);
        String d = normalize(description);

        CareerTrack track = trackOf(t);
        boolean inferred = false;
        if ((track == CareerTrack.UNKNOWN || track == CareerTrack.OTHER_TECH) && !d.isEmpty()) {
            CareerTrack fromDescription = trackFromDescription(d);
            if (fromDescription != CareerTrack.UNKNOWN) {
                track = fromDescription;
                inferred = true;
            }
        }
        if (track == CareerTrack.UNKNOWN && GENERIC_PROGRAM.matcher(t).find()) {
            track = CareerTrack.TECH_PROGRAM;
            inferred = true;
        }

        String combined = t + " " + d;
        List<Signal> devsecops = signals(DEVSECOPS_SIGNALS, combined);
        List<Signal> operational = signals(OPERATIONAL, combined);
        List<Signal> engineering = signals(ENGINEERING, combined);

        Matcher supportTitle = OPERATIONAL_TITLE.matcher(t);
        boolean operationalTitle = supportTitle.find() && !ENGINEERING_TRACKS.contains(track);
        if (operationalTitle) {
            operational = new ArrayList<>(operational);
            operational.add(0, new Signal("Cargo de suporte/atendimento", TechCatalog.snippet(t, supportTitle.start(), supportTitle.end())));
        }

        OpportunityType type;
        if (operationalTitle && engineering.size() < operational.size() + 2) {
            type = OpportunityType.OPERATIONAL;
        } else if (operational.size() >= 2 && operational.size() >= engineering.size()) {
            type = OpportunityType.OPERATIONAL;
        } else if (engineering.size() >= 2 && operational.isEmpty()) {
            type = OpportunityType.ENGINEERING;
        } else if (!engineering.isEmpty() && !operational.isEmpty()) {
            type = OpportunityType.MIXED;
        } else if (engineering.size() >= 2) {
            type = OpportunityType.ENGINEERING;
        } else {
            type = OpportunityType.UNKNOWN;
        }
        return new Classification(track, inferred, devsecops, type, operational, engineering);
    }

    private static CareerTrack trackOf(String normalizedTitle) {
        if (normalizedTitle.isEmpty()) return CareerTrack.UNKNOWN;
        for (var entry : TITLE_TRACKS.entrySet()) {
            if (entry.getValue().matcher(normalizedTitle).find()) {
                return entry.getKey();
            }
        }
        return CareerTrack.UNKNOWN;
    }

    /**
     * Para títulos genéricos ("Programa Trainee 2026"), infere a trilha pela trilha mais citada na descrição.
     * Só considera trilhas de tecnologia com termos específicos (ignora OTHER_TECH).
     */
    private static CareerTrack trackFromDescription(String normalizedDescription) {
        CareerTrack best = CareerTrack.UNKNOWN;
        int bestCount = 0;
        for (var entry : TITLE_TRACKS.entrySet()) {
            if (entry.getKey() == CareerTrack.OTHER_TECH) continue;
            Matcher m = entry.getValue().matcher(normalizedDescription);
            int count = 0;
            while (m.find()) count++;
            if (count > bestCount) {
                best = entry.getKey();
                bestCount = count;
            }
        }
        return bestCount >= 2 ? best : CareerTrack.UNKNOWN;
    }

    private static List<Signal> signals(Map<String, Pattern> catalog, String text) {
        List<Signal> found = new ArrayList<>();
        for (var entry : catalog.entrySet()) {
            Matcher m = entry.getValue().matcher(text);
            if (m.find()) {
                found.add(new Signal(entry.getKey(), TechCatalog.snippet(text, m.start(), m.end())));
            }
        }
        return found;
    }

    private static Pattern p(String regex) {
        return Pattern.compile(regex);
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
