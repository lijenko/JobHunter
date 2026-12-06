package com.jobhunter.job.application;

import com.jobhunter.job.domain.Seniority;
import com.jobhunter.job.domain.WorkMode;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converte títulos, senioridade e modalidade para valores internos padronizados.
 */
@Component
public class JobNormalizer {

    /** Regras avaliadas em ordem: as mais específicas primeiro. */
    private static final Map<Pattern, String> TITLE_RULES = new java.util.LinkedHashMap<>();

    static {
        TITLE_RULES.put(Pattern.compile("(site reliability|sre)", Pattern.CASE_INSENSITIVE), "SRE");
        TITLE_RULES.put(Pattern.compile("devops", Pattern.CASE_INSENSITIVE), "DevOps Engineer");
        TITLE_RULES.put(Pattern.compile("(qa|quality|sdet|test)", Pattern.CASE_INSENSITIVE), "QA Engineer");
        TITLE_RULES.put(Pattern.compile("data engineer", Pattern.CASE_INSENSITIVE), "Data Engineer");
        TITLE_RULES.put(Pattern.compile("cloud", Pattern.CASE_INSENSITIVE), "Cloud Engineer");
        TITLE_RULES.put(Pattern.compile("full ?stack", Pattern.CASE_INSENSITIVE), "Full Stack Developer");
        TITLE_RULES.put(Pattern.compile("back.?end", Pattern.CASE_INSENSITIVE), "Backend Developer");
        // Aceita linguagem neutra usada em vagas BR: "Engenheiro(a) de Software",
        // "Desenvolvedor(a)", "Pessoa Desenvolvedora" — e siglas como SDE / SWE.
        TITLE_RULES.put(Pattern.compile(
                "(pessoa desenvolvedora"
                        + "|desenvolvedor(?:\\(a\\)|a|\\(as\\))?"
                        + "|engenheir(?:o|a|o\\(a\\)|a\\(o\\))\\s*(?:\\(a\\))?\\s*de\\s*software"
                        + "|software\\s+(?:development\\s+)?engineer"
                        + "|\\bsde\\b|\\bswe\\b)", Pattern.CASE_INSENSITIVE), "Software Engineer");
    }

    private static final Pattern SENIOR_PATTERN =
            Pattern.compile("\\b(senior|s[êe]nior|sr\\.?|especialista|staff|principal|lead|tech ?lead|manager|gerente|coordenador|director|diretor|architect|arquitet[oa])\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern JUNIOR_PATTERN =
            Pattern.compile("\\b(junior|j[úu]nior|jr\\.?|entry.?level|associate)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRAINEE_PATTERN =
            Pattern.compile("\\btrainee\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern INTERN_PATTERN =
            Pattern.compile("\\b(est[áa]gio|estagi[áa]ri[oa]|intern(ship)?)\\b", Pattern.CASE_INSENSITIVE);
    /** Jovem Aprendiz é contrato de aprendizagem (como estágio). No título basta "aprendiz". */
    private static final Pattern APPRENTICE_TITLE =
            Pattern.compile("\\b(aprendiz|apprentice(ship)?)\\b", Pattern.CASE_INSENSITIVE);
    /** Na descrição só a forma explícita, para não confundir com "cultura de aprendizagem". */
    private static final Pattern APPRENTICE_DESCRIPTION =
            Pattern.compile("\\b(jovem aprendiz|programa (de )?jovem aprendiz|apprenticeship)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MID_PATTERN =
            Pattern.compile("\\b(pleno|mid.?level|pl\\b)\\b", Pattern.CASE_INSENSITIVE);

    // Níveis por numeral romano (case-sensitive, apenas maiúsculas):
    // I = júnior; II = pleno; III/IV/V = senior (ex.: "Backend Java/Kotlin III")
    private static final Pattern LEVEL_SENIOR_ROMAN = Pattern.compile("\\b(III|IV|V)\\b");
    private static final Pattern LEVEL_MID_ROMAN = Pattern.compile("\\bII\\b");
    private static final Pattern LEVEL_JUNIOR_ROMAN = Pattern.compile("\\bI\\b");

    private static final Pattern REMOTE_PATTERN =
            Pattern.compile("\\b(remot[oa]|remote|home ?office|anywhere)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern HYBRID_PATTERN =
            Pattern.compile("\\b(h[íi]brid[oa]|hybrid)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ONSITE_PATTERN =
            Pattern.compile("\\b(presencial|on.?site|in.?office)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern YEARS_PATTERN =
            Pattern.compile("(\\d+)\\s*\\+?\\s*(anos|years|yrs)", Pattern.CASE_INSENSITIVE);

    public String normalizeTitle(String title) {
        if (title == null) return null;
        String clean = stripAccents(title).trim();
        for (var entry : TITLE_RULES.entrySet()) {
            if (entry.getKey().matcher(clean).find()) {
                return entry.getValue();
            }
        }
        return clean;
    }

    /**
     * Detecção de senioridade por prioridade: título primeiro, depois descrição.
     */
    public Seniority detectSeniority(String title, String description) {
        if (title != null && APPRENTICE_TITLE.matcher(title).find()) return Seniority.INTERN;
        Seniority fromTitle = detect(title);
        if (fromTitle != Seniority.UNKNOWN) return fromTitle;
        if (description != null && APPRENTICE_DESCRIPTION.matcher(description).find()) return Seniority.INTERN;

        // Anos de experiência exigidos na descrição
        if (description != null) {
            Matcher m = YEARS_PATTERN.matcher(description);
            while (m.find()) {
                int years = Integer.parseInt(m.group(1));
                if (years >= 5) return Seniority.SENIOR;
            }
        }
        return detect(description);
    }

    private Seniority detect(String text) {
        if (text == null || text.isBlank()) return Seniority.UNKNOWN;
        if (INTERN_PATTERN.matcher(text).find()) return Seniority.INTERN;
        if (TRAINEE_PATTERN.matcher(text).find()) return Seniority.TRAINEE;
        // Numerais romanos III/IV/V indicam nível avançado (equivalente a senior)
        if (LEVEL_SENIOR_ROMAN.matcher(text).find()) return Seniority.SENIOR;
        if (SENIOR_PATTERN.matcher(text).find()) return Seniority.SENIOR;
        if (LEVEL_MID_ROMAN.matcher(text).find()) return Seniority.MID;
        if (MID_PATTERN.matcher(text).find()) return Seniority.MID;
        if (JUNIOR_PATTERN.matcher(text).find()) return Seniority.JUNIOR;
        if (LEVEL_JUNIOR_ROMAN.matcher(text).find()) return Seniority.JUNIOR;
        return Seniority.UNKNOWN;
    }

    public WorkMode detectWorkMode(String location, String description) {
        String combined = (location == null ? "" : location) + " " + (description == null ? "" : description);
        if (REMOTE_PATTERN.matcher(combined).find()) return WorkMode.REMOTE;
        if (HYBRID_PATTERN.matcher(combined).find()) return WorkMode.HYBRID;
        if (ONSITE_PATTERN.matcher(combined).find()) return WorkMode.ONSITE;
        return WorkMode.UNKNOWN;
    }

    public String normalizeLocation(String location) {
        if (location == null) return "";
        return stripAccents(location).toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", "-");
    }

    private static final Pattern CITY_SEPARATOR = Pattern.compile("[,;|\u2014\u2013]| - | / ");
    private static final Pattern GENERIC_CITY = Pattern.compile(
            "^(brasil|brazil|remot\\w*|remote|anywhere|latam|home ?office|hibrid\\w*|hybrid|presencial"
                    + "|\\d+ (locations?|locais|localidades))$");

    /**
     * Cidade do local para comparar vagas entre fontes ("São Paulo, SP, Brasil" e "Sao Paulo, Brazil" →
     * "sao paulo"). Vazio quando o local não diz a cidade ("Brasil", "Remoto", "2 Locations"). A região
     * metropolitana do LinkedIn ("Porto Alegre e Região", "Greater São Paulo Area") vale como a cidade, e o
     * formato do Vagas.com ("Rio de Janeiro / RJ …") também é reconhecido.
     */
    public String cityKey(String location) {
        if (location == null || location.isBlank()) return "";
        String first = CITY_SEPARATOR.split(stripAccents(location).toLowerCase(Locale.ROOT).trim(), 2)[0]
                .replaceAll("\\s+", " ").trim()
                .replaceAll(" e regiao$", "")
                .replaceAll("^greater (.+?) area$", "$1")
                .trim();
        return GENERIC_CITY.matcher(first).matches() ? "" : first;
    }

    /** Mesma cidade, ou uma das fontes não informa a cidade. */
    public boolean sameCityOrUnknown(String a, String b) {
        String ca = cityKey(a);
        String cb = cityKey(b);
        return ca.isEmpty() || cb.isEmpty() || ca.equals(cb);
    }

    /**
     * Marca de MODALIDADE remota no título: "Trabalho Remoto", "Remote Work", "100% remoto", "home office" ou
     * "Remoto" isolado entre separadores ("… - Remoto | REF#1", "(Remoto)"). "Remoto" como parte do nome do
     * cargo ("Analista de Suporte Remoto", "Sensoriamento Remoto") não é modalidade.
     */
    private static final Pattern REMOTE_MODE_IN_TITLE = Pattern.compile(
            "(?i)\\b(?:trabalho|work|vaga|modelo|regime)\\s+remot(?:o|a|e)\\b"
                    + "|\\b100\\s*%\\s*remot(?:o|a|e)\\b"
                    + "|\\bremote\\s+(?:work|job|position|role|first)\\b"
                    + "|\\bhome\\s?office\\b|\\banywhere\\b"
                    + "|(?:^|[-\u2013\u2014|(\\[,/])\\s*remot(?:o|a|e)\\s*(?:$|[-\u2013\u2014|)\\],/])");

    /**
     * Vaga anunciada como remota no TÍTULO (marca de modalidade) ou no LOCAL ("Remoto", "Campinas — Remoto").
     * A descrição não conta: "suporte remoto a clientes" não faz a vaga ser remota.
     */
    public boolean remoteByTitleOrLocation(String title, String location) {
        return (title != null && REMOTE_MODE_IN_TITLE.matcher(title).find())
                || (location != null && REMOTE_PATTERN.matcher(location).find());
    }

    /**
     * Mesmo lugar para fins de deduplicação: mesma cidade (ou cidade não informada) ou os dois anúncios são de
     * vaga remota — empresas publicam a MESMA vaga remota em várias cidades ("Brasil", "São Paulo, SP",
     * "Rio de Janeiro e Região"), e a cidade do anúncio não distingue a vaga.
     */
    public boolean samePlace(String titleA, String locationA, String titleB, String locationB) {
        return sameCityOrUnknown(locationA, locationB)
                || (remoteByTitleOrLocation(titleA, locationA) && remoteByTitleOrLocation(titleB, locationB));
    }

    /** Chave do lugar para agrupar cópias: "(remoto)" para vaga anunciada como remota, senão a cidade. */
    public String placeKey(String title, String location) {
        return remoteByTitleOrLocation(title, location) ? "(remoto)" : cityKey(location);
    }

    /**
     * Código de referência do ANÚNCIO, não da vaga: empresas republicam a mesma vaga trocando só o código.
     * <ul>
     *   <li>"… | REF#308181" (BairesDev);</li>
     *   <li>número de requisição no início: "8385 - Tech Lead .NET", "22408-Arquiteto Devops", "03104/2026 - …";</li>
     *   <li>número de requisição no fim: "Software Quality Analyst II - 12049".</li>
     * </ul>
     * Anos ("Trainee - 2027") e níveis ("Developer II", "B1") não são códigos e continuam no título.
     */
    private static final Pattern REFERENCE_CODE = Pattern.compile(
            "(?i)\\bref\\s*[#:.\\-]?\\s*\\d{3,}\\b"
                    + "|^\\s*(?!(?:19|20)\\d{2}\\s*[-\u2013\u2014:|])\\d{3,}(?:/\\d{2,4})?\\s*[-\u2013\u2014:|]\\s*"
                    + "|\\s*[-\u2013\u2014|]\\s*(?!(?:19|20)\\d{2}\\s*$)\\d{4,}\\s*$");

    /**
     * Chave de deduplicação entre fontes: título bruto sem acentos, pontuação,
     * espaços extras nem código de referência do anúncio. "IT Developer I- Full Stack " e
     * "IT Developer I - Full Stack" geram a mesma chave, assim como "Dev Java | REF#301101" e
     * "Dev Java | REF#306445"; "Developer I" e "Developer II" continuam distintos.
     */
    public String dedupKey(String title) {
        if (title == null) return "";
        String key = plainKey(REFERENCE_CODE.matcher(title).replaceAll(" "));
        // Título que é só um código: mantém como está
        return key.isEmpty() ? plainKey(title) : key;
    }

    private String plainKey(String title) {
        return stripAccents(title).toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }

    private String stripAccents(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
    }
}

