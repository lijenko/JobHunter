package com.jobhunter.matching.application;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Catálogo de tecnologias conhecidas: detecta menções em textos (com trecho de evidência),
 * normaliza nomes de skills do perfil e indica transferibilidade entre tecnologias
 * (ex.: Java → C#), sem tratá-la como experiência comprovada.
 */
public final class TechCatalog {

    public record Entry(String name, Pattern pattern, List<String> aliases, Set<String> transferableFrom) {
    }

    public record Mention(String technology, String evidence) {
    }

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();

    private static void add(String name, String regex, List<String> aliases, Set<String> transferableFrom) {
        ENTRIES.put(name, new Entry(name, Pattern.compile(regex, FLAGS), aliases, transferableFrom));
    }

    private static void add(String name, String regex, String... aliases) {
        add(name, regex, List.of(aliases), Set.of());
    }

    static {
        add("Java", "\\bjava\\b(?!\\s*script)");
        add("Spring Boot", "\\bspring\\s*-?boot\\b", "springboot");
        add("Spring", "\\bspring\\b(?!\\s*-?boot)", "spring framework");
        add("Kotlin", "\\bkotlin\\b", List.of(), Set.of("Java"));
        add("C#", "(?<![\\w])c#(?![\\w])|\\bcsharp\\b", List.of("c sharp"), Set.of("Java"));
        add(".NET", "(?<![\\w.])\\.net\\b|\\bdotnet\\b|\\basp\\.net\\b", List.of("dotnet", "asp.net"), Set.of("Java", "C#"));
        add("Scala", "\\bscala\\b", List.of(), Set.of("Java"));
        add("Python", "\\bpython\\b");
        add("Go", "\\bgolang\\b|(?-i:\\bGo\\b)", "golang");
        add("JavaScript", "\\bjavascript\\b|\\becmascript\\b", List.of("js"), Set.of("TypeScript", "Node.js"));
        add("TypeScript", "\\btypescript\\b", List.of("ts"), Set.of("JavaScript"));
        add("Node.js", "\\bnode(?:\\.?js)?\\b", List.of("node", "nodejs"), Set.of());
        add("React Native", "\\breact\\s*native\\b", List.of(), Set.of("React"));
        add("React", "\\breact(?:\\.?js)?\\b(?!\\s*native)", "reactjs");
        add("Angular", "\\bangular(?:js)?\\b", List.of(), Set.of("React"));
        add("Vue.js", "\\bvue(?:\\.?js)?\\b", List.of("vue"), Set.of("React"));
        add("PHP", "\\bphp\\b");
        add("Ruby", "\\bruby\\b|\\brails\\b");
        add("Rust", "\\brust\\b");
        add("SQL", "\\bsql\\b(?!\\s*server)");
        add("PostgreSQL", "\\bpostgres(?:ql)?\\b", List.of("postgres"), Set.of("SQL"));
        add("MySQL", "\\bmysql\\b", List.of(), Set.of("SQL", "PostgreSQL"));
        add("SQL Server", "\\bsql\\s*server\\b", List.of("mssql"), Set.of("SQL", "PostgreSQL"));
        add("Oracle Database", "\\boracle\\b(?!\\s*cloud)|\\bpl/sql\\b", List.of("oracle"), Set.of("SQL", "PostgreSQL"));
        add("MongoDB", "\\bmongo(?:db)?\\b", "mongo");
        add("Redis", "\\bredis\\b");
        add("Kafka", "\\bkafka\\b");
        add("RabbitMQ", "\\brabbit\\s*mq\\b");
        add("REST", "\\brest(?:ful)?\\b(?!\\s+of\\b)", "rest api", "apis rest", "restful");
        add("GraphQL", "\\bgraphql\\b");
        add("Microservices", "\\bmicro-?servi[cç]os?\\b|\\bmicroservices?\\b", "microsserviços", "microsservicos");
        add("Docker", "\\bdocker\\b");
        add("Kubernetes", "\\bkubernetes\\b|\\bk8s\\b", List.of("k8s"), Set.of("Docker"));
        add("OpenShift", "\\bopenshift\\b", List.of(), Set.of("Kubernetes", "Docker"));
        add("Helm", "\\bhelm\\b", List.of(), Set.of("Kubernetes"));
        add("Terraform", "\\bterraform\\b", List.of(), Set.of());
        add("Ansible", "\\bansible\\b", List.of(), Set.of());
        add("CloudFormation", "\\bcloudformation\\b", List.of(), Set.of("Terraform"));
        add("AWS", "\\baws\\b|amazon\\s+web\\s+services", "amazon web services");
        add("Azure", "\\bazure\\b(?!\\s*devops)", List.of(), Set.of("AWS", "GCP"));
        add("GCP", "\\bgcp\\b|google\\s+cloud", List.of("google cloud"), Set.of("AWS", "Azure"));
        add("Linux", "\\blinux\\b");
        add("Windows Server", "\\bwindows\\s*server\\b");
        add("Bash", "\\bbash\\b|\\bshell\\s*script", "shell", "shell script");
        add("PowerShell", "\\bpowershell\\b");
        add("Git", "\\bgit\\b");
        add("GitHub Actions", "\\bgithub\\s*actions\\b");
        add("GitLab CI", "\\bgitlab(?:\\s*-?ci)?\\b", List.of("gitlab"), Set.of("GitHub Actions", "CI/CD"));
        add("Jenkins", "\\bjenkins\\b", List.of(), Set.of("GitHub Actions", "CI/CD"));
        add("Azure DevOps", "\\bazure\\s*devops\\b", List.of(), Set.of("GitHub Actions", "CI/CD"));
        add("ArgoCD", "\\bargo\\s*-?cd\\b", List.of(), Set.of("CI/CD", "Kubernetes"));
        add("CI/CD", "\\bci\\s*/\\s*cd\\b|\\bci-cd\\b|integra[cç][aã]o\\s+cont[ií]nua|entrega\\s+cont[ií]nua"
                + "|continuous\\s+(?:integration|delivery|deployment)", "ci cd", "cicd", "ci-cd");
        add("GHCR", "\\bghcr\\b|github\\s+container\\s+registry");
        add("Prometheus", "\\bprometheus\\b");
        add("Grafana", "\\bgrafana\\b");
        add("Datadog", "\\bdatadog\\b", List.of(), Set.of("Prometheus", "Grafana"));
        add("ELK", "\\belk\\b|\\belastic\\s*search\\b|\\bkibana\\b|\\blogstash\\b", "elasticsearch", "kibana");
        add("OpenTelemetry", "\\bopen\\s*telemetry\\b", "otel");
        add("Observability", "\\bobservabilidade\\b|\\bobservability\\b", "observabilidade");
        add("Nginx", "\\bnginx\\b");
        add("Networking", "\\bredes\\b(?!\\s+sociais)|\\bnetworking\\b|\\btcp/ip\\b|\\bdns\\b", "redes", "tcp/ip");
        add("VPN", "\\bvpn\\b");
        add("Firewall", "\\bfirewalls?\\b");
        add("IAM", "\\biam\\b");
        add("OWASP", "\\bowasp\\b");
        add("SAST/DAST", "\\bsast\\b|\\bdast\\b", "sast", "dast");
        add("SonarQube", "\\bsonar(?:qube|cloud)?\\b", "sonar");
        add("Snyk", "\\bsnyk\\b");
        add("Trivy", "\\btrivy\\b");
        add("HashiCorp Vault", "\\bhashicorp\\s*vault\\b", "vault");
        add("Application Security", "\\bappsec\\b|application\\s+security|seguran[cç]a\\s+de\\s+aplica[cç](?:[õo]es|[ãa]o)", "appsec");
        add("DevSecOps", "\\bdevsecops\\b");
        add("Selenium", "\\bselenium\\b");
        add("Cypress", "\\bcypress\\b");
        add("Appium", "\\bappium\\b");
        add("Cucumber", "\\bcucumber\\b|\\bbdd\\b", "bdd");
        add("JUnit", "\\bjunit\\b");
        add("Playwright", "\\bplaywright\\b");
        add("Spark", "\\bspark\\b");
        add("Airflow", "\\bairflow\\b");
        add("Machine Learning", "machine\\s+learning|aprendizado\\s+de\\s+m[aá]quina", "ml");
    }

    private TechCatalog() {
    }

    public static Optional<Entry> entry(String canonicalName) {
        return Optional.ofNullable(ENTRIES.get(canonicalName));
    }

    /** Tecnologias citadas no texto, em ordem de catálogo, com um trecho de evidência. */
    public static List<Mention> detect(String text) {
        List<Mention> mentions = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return mentions;
        }
        for (Entry entry : ENTRIES.values()) {
            Matcher m = entry.pattern().matcher(text);
            if (m.find()) {
                mentions.add(new Mention(entry.name(), snippet(text, m.start(), m.end())));
            }
        }
        return mentions;
    }

    /**
     * Converte o nome de uma skill do perfil para o nome canônico do catálogo
     * ("Node" → "Node.js", "Postgres" → "PostgreSQL"). Retorna vazio para skills fora do catálogo.
     */
    public static Optional<String> canonicalize(String skillName) {
        if (skillName == null || skillName.isBlank()) {
            return Optional.empty();
        }
        String key = key(skillName);
        for (Entry entry : ENTRIES.values()) {
            if (key(entry.name()).equals(key) || entry.aliases().stream().anyMatch(a -> key(a).equals(key))) {
                return Optional.of(entry.name());
            }
        }
        List<Mention> found = detect(skillName);
        return found.size() == 1 ? Optional.of(found.get(0).technology()) : Optional.empty();
    }

    /** Tecnologias do catálogo das quais a experiência em {@code canonicalName} é parcialmente transferível. */
    public static Set<String> transferableFrom(String canonicalName) {
        Entry entry = ENTRIES.get(canonicalName);
        return entry == null ? Set.of() : entry.transferableFrom();
    }

    static String snippet(String text, int start, int end) {
        int from = Math.max(0, start - 60);
        int to = Math.min(text.length(), end + 60);
        String s = text.substring(from, to).replaceAll("\\s+", " ").trim();
        return (from > 0 ? "…" : "") + s + (to < text.length() ? "…" : "");
    }

    private static String key(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }
}
