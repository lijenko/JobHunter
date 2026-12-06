package com.jobhunter.job.application;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extrai informações úteis da descrição da vaga: salário/bolsa,
 * duração de contrato e benefícios. Muito comum em vagas de trainee,
 * que costumam informar salário e tempo de programa.
 */
@Component
public class JobInfoExtractor {

    /** Valor monetário, ex.: R$ 3.500,00 | R$3500 | R$ 3.500 */
    private static final String MONEY = "R\\$\\s?\\d{1,3}(?:[.,]\\d{3})*(?:,\\d{2})?";

    /** "Salário: R$ X", "bolsa de R$ X", "remuneração R$ X a R$ Y" */
    private static final Pattern SALARY_CONTEXT = Pattern.compile(
            "(?i)(sal[áa]rio|bolsa(?:[- ]aux[íi]lio)?|remunera[çc][ãa]o|subs[íi]dio)[^\\n\\r.]{0,50}?(" + MONEY
                    + ")(?:\\s*(?:a|at[ée]|-|–)\\s*(" + MONEY + "))?");

    /** Faixa isolada: "R$ 3.000 a R$ 4.500" */
    private static final Pattern SALARY_RANGE = Pattern.compile(
            "(?i)(" + MONEY + ")\\s*(?:a|at[ée]|-|–)\\s*(" + MONEY + ")");

    /** Duração de contrato/programa: "contrato de 24 meses", "programa de 2 anos", "duração: 18 meses" */
    private static final Pattern CONTRACT = Pattern.compile(
            "(?i)(contrato|programa|dura[çc][ãa]o|per[íi]odo)[^\\n\\r.]{0,30}?(\\d{1,2})\\s*(meses|m[êe]s|anos?)");

    /** CLT, PJ, temporário, efetivação */
    private static final Pattern CONTRACT_TYPE = Pattern.compile(
            "(?i)\\b(CLT|PJ|tempor[áa]ri[oa]|possibilidade de efetiva[çc][ãa]o|efetiva[çc][ãa]o)\\b");

    private static final Map<String, Pattern> BENEFIT_PATTERNS = Map.ofEntries(
            Map.entry("Vale Refeição", Pattern.compile("(?i)vale[- ]refei[çc][ãa]o|\\bVR\\b")),
            Map.entry("Vale Alimentação", Pattern.compile("(?i)vale[- ]alimenta[çc][ãa]o|\\bVA\\b")),
            Map.entry("Vale Transporte", Pattern.compile("(?i)vale[- ]transporte|\\bVT\\b")),
            Map.entry("Plano de Saúde", Pattern.compile("(?i)plano de sa[úu]de|assist[êe]ncia m[ée]dica|conv[êe]nio m[ée]dico")),
            Map.entry("Plano Odontológico", Pattern.compile("(?i)odontol[óo]gic[oa]")),
            Map.entry("Gympass/Wellhub", Pattern.compile("(?i)gympass|wellhub|totalpass")),
            Map.entry("Seguro de Vida", Pattern.compile("(?i)seguro de vida")),
            Map.entry("PLR/Bônus", Pattern.compile("(?i)\\bPLR\\b|participa[çc][ãa]o nos lucros|b[ôo]nus")),
            Map.entry("Previdência Privada", Pattern.compile("(?i)previd[êe]ncia privada")),
            Map.entry("Auxílio Home Office", Pattern.compile("(?i)aux[íi]lio home ?office|ajuda de custo home ?office")),
            Map.entry("Horário Flexível", Pattern.compile("(?i)hor[áa]rio flex[íi]vel|flexibilidade de hor[áa]rio")),
            Map.entry("Day Off", Pattern.compile("(?i)day ?off")),
            Map.entry("Auxílio Creche", Pattern.compile("(?i)aux[íi]lio creche")),
            Map.entry("Cursos/Educação", Pattern.compile("(?i)udemy|alura|aux[íi]lio educa[çc][ãa]o|bolsa de estudos|desconto em cursos")),
            Map.entry("Apoio Psicológico", Pattern.compile("(?i)apoio psicol[óo]gico|sa[úu]de mental|zenklub|vittude"))
    );

    public ExtractedInfo extract(String title, String description) {
        String text = (title == null ? "" : title) + "\n" + (description == null ? "" : description);
        if (text.isBlank()) {
            return new ExtractedInfo(null, null, null);
        }
        return new ExtractedInfo(extractSalary(text), extractContract(text), extractBenefits(text));
    }

    private String extractSalary(String text) {
        Matcher context = SALARY_CONTEXT.matcher(text);
        if (context.find()) {
            String min = context.group(2);
            String max = context.group(3);
            return max != null ? min + " a " + max : min;
        }
        Matcher range = SALARY_RANGE.matcher(text);
        if (range.find()) {
            return range.group(1) + " a " + range.group(2);
        }
        return null;
    }

    private String extractContract(String text) {
        List<String> parts = new ArrayList<>();
        Matcher duration = CONTRACT.matcher(text);
        if (duration.find()) {
            parts.add(duration.group(1).toLowerCase() + " de " + duration.group(2) + " " + duration.group(3).toLowerCase());
        }
        Matcher type = CONTRACT_TYPE.matcher(text);
        if (type.find()) {
            parts.add(type.group(1));
        }
        return parts.isEmpty() ? null : String.join(" — ", parts);
    }

    private String extractBenefits(String text) {
        Set<String> found = new LinkedHashSet<>();
        for (var entry : BENEFIT_PATTERNS.entrySet()) {
            if (entry.getValue().matcher(text).find()) {
                found.add(entry.getKey());
            }
        }
        if (found.isEmpty()) {
            return null;
        }
        String joined = String.join(", ", found);
        return joined.length() > 500 ? joined.substring(0, 500) : joined;
    }

    public record ExtractedInfo(String salary, String contract, String benefits) {
    }
}

