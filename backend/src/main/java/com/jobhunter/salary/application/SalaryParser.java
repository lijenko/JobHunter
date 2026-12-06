package com.jobhunter.salary.application;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converte textos de salário extraídos da vaga ("R$ 3.500,00", "R$ 3.000 a R$ 4.500")
 * em valores mensais (BRL) e identifica o tipo de contratação (CLT, PJ, estágio, bolsa).
 * Nunca estima: apenas interpreta o que a vaga informa.
 */
public final class SalaryParser {

    public enum ContractType { CLT, PJ, ESTAGIO, BOLSA, UNKNOWN }

    public record ParsedSalary(Integer min, Integer max, ContractType contractType) {
        public boolean hasValue() {
            return min != null;
        }

        public Integer midpoint() {
            if (min == null) return null;
            return max == null ? min : (min + max) / 2;
        }
    }

    private static final Pattern MONEY = Pattern.compile("R\\$\\s?(\\d{1,3}(?:[.,]\\d{3})+|\\d+)(?:,(\\d{2}))?");

    private static final Pattern INTERNSHIP = Pattern.compile(
            "(?i)\\best[áa]gio\\b|\\bestagi[áa]ri[oa]\\b|bolsa[- ]aux[íi]lio|\\binternship\\b");
    private static final Pattern SCHOLARSHIP = Pattern.compile(
            "(?i)bolsa\\s+de\\s+(forma[çc][ãa]o|estudos?\\s+mensal)|\\bbolsa\\s+mensal\\b");
    private static final Pattern PJ = Pattern.compile("(?i)\\bPJ\\b|pessoa\\s+jur[íi]dica");
    private static final Pattern CLT = Pattern.compile("(?i)\\bCLT\\b|carteira\\s+assinada|regime\\s+celetista");

    /** Faixa plausível de salário mensal; valores fora disso (ex.: anuais, VR) são ignorados. */
    private static final int MIN_MONTHLY = 500;
    private static final int MAX_MONTHLY = 80_000;

    private SalaryParser() {
    }

    public static ParsedSalary parse(String salaryInfo, String fullText) {
        List<Integer> amounts = amounts(salaryInfo);
        Integer min = amounts.isEmpty() ? null : amounts.get(0);
        Integer max = amounts.size() > 1 ? amounts.get(1) : min;
        if (min != null && max != null && max < min) {
            int tmp = min;
            min = max;
            max = tmp;
        }
        return new ParsedSalary(min, max, contractType(fullText));
    }

    static List<Integer> amounts(String text) {
        List<Integer> values = new ArrayList<>();
        if (text == null) return values;
        Matcher m = MONEY.matcher(text);
        while (m.find()) {
            String integerPart = m.group(1).replace(".", "").replace(",", "");
            try {
                int value = Integer.parseInt(integerPart);
                if (value >= MIN_MONTHLY && value <= MAX_MONTHLY) {
                    values.add(value);
                }
            } catch (NumberFormatException ignored) {
                // valor fora do intervalo de int: ignorado
            }
        }
        return values;
    }

    public static ContractType contractType(String text) {
        if (text == null || text.isBlank()) return ContractType.UNKNOWN;
        if (INTERNSHIP.matcher(text).find()) return ContractType.ESTAGIO;
        if (SCHOLARSHIP.matcher(text).find()) return ContractType.BOLSA;
        boolean pj = PJ.matcher(text).find();
        boolean clt = CLT.matcher(text).find();
        if (clt && !pj) return ContractType.CLT;
        if (pj && !clt) return ContractType.PJ;
        return ContractType.UNKNOWN;
    }
}
