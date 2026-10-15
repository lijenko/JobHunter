package com.jobhunter.matching.application;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detecta vagas afirmativas/exclusivas para grupos aos quais o usuário não pertence
 * (PCD, mulheres, LGBTQIA+, pessoas trans, indígenas, 50+...). Vagas afirmativas para
 * pessoas negras (pretas e pardas) continuam elegíveis.
 *
 * <p>O título é avaliado inteiro. Na descrição, só os trechos logo após termos de exclusividade
 * ("exclusiva", "afirmativa", "destinada", "reservada") contam — frases genéricas de
 * diversidade ("pessoas com deficiência são bem-vindas") não excluem a vaga.</p>
 */
public final class AffirmativeActionFilter {

    private static final Pattern WOMEN = Pattern.compile("\\b(mulher\\w*|women|female|feminin\\w*)\\b");
    private static final Pattern ELIGIBLE = Pattern.compile("\\b(negr[oa]s?|pret[oa]s?|pard[oa]s?|black)\\b");
    private static final Pattern OTHER_GROUPS = Pattern.compile(
            "\\b(pcds?|deficien\\w*|disabilit\\w*|disabled|lgbt\\w*|trans|transgener\\w*|indigen\\w*"
                    + "|refugiad\\w*|neurodivergen\\w*|autis\\w*)\\b|\\b(50|60)\\s?\\+");
    private static final Pattern EXCLUSIVITY_MARKER = Pattern.compile(
            "\\b(exclusiv\\w*|afirmativ\\w*|affirmative|destinad\\w*|reservad\\w*)\\b");
    private static final Pattern NOT_EXCLUSIVE = Pattern.compile(
            "\\b(tambem|also|inclusive|preferencial\\w*|preferably|preference)\\b");
    private static final Pattern NEGATION = Pattern.compile("\\b(nao|not|or not|ou nao)\\b");
    /** Referência à vaga em si (singular) — "vagas/oportunidades" no plural são declarações gerais. */
    private static final Pattern VACANCY_CONTEXT = Pattern.compile(
            "\\b(vaga|processo seletivo|selecao|oportunidade|posicao|cargo|position|role|job|opening)\\b");
    private static final int DESCRIPTION_WINDOW = 90;

    private AffirmativeActionFilter() {
    }

    /** true quando a vaga é restrita a um grupo para o qual o usuário não é elegível. */
    public static boolean isRestrictedToIneligibleGroup(String title, String description) {
        String normalizedTitle = normalize(title);
        if (!NOT_EXCLUSIVE.matcher(normalizedTitle).find() && isIneligible(normalizedTitle)) {
            return true;
        }
        String text = normalize(description);
        Matcher marker = EXCLUSIVITY_MARKER.matcher(text);
        while (marker.find()) {
            String before = text.substring(Math.max(0, marker.start() - 40), marker.start());
            String window = sentenceWindow(text, marker.start(), marker.end());
            int group = firstGroupMention(window);
            if (group < 0) {
                continue;
            }
            String lead = before + " " + window.substring(0, group);
            // "também destinada a PCD", "preferencialmente", "exclusivas ou não" = vaga aberta a todos
            if (NOT_EXCLUSIVE.matcher(lead).find() || NEGATION.matcher(window.substring(0, group)).find()) {
                continue;
            }
            // A exclusividade precisa se referir a ESTA vaga ("vaga exclusiva", "processo seletivo
            // afirmativo") — não a benefícios ("auxílio destinado a pais de filhos com deficiência")
            // nem a declarações gerais da empresa ("contamos com oportunidades afirmativas para...")
            if (!VACANCY_CONTEXT.matcher(lead).find()) {
                continue;
            }
            if (isIneligible(window)) {
                return true;
            }
        }
        return false;
    }

    /** Trecho a partir do marcador, limitado ao fim da frase e a DESCRIPTION_WINDOW caracteres. */
    private static String sentenceWindow(String text, int start, int markerEnd) {
        int end = Math.min(text.length(), markerEnd + DESCRIPTION_WINDOW);
        for (int i = markerEnd; i < end; i++) {
            char c = text.charAt(i);
            if (c == '.' || c == ';' || c == '!' || c == '\n') {
                end = i;
                break;
            }
        }
        return text.substring(start, end);
    }

    private static int firstGroupMention(String window) {
        int first = -1;
        for (Pattern p : new Pattern[]{WOMEN, ELIGIBLE, OTHER_GROUPS}) {
            Matcher m = p.matcher(window);
            if (m.find() && (first < 0 || m.start() < first)) {
                first = m.start();
            }
        }
        return first;
    }

    private static boolean isIneligible(String text) {
        if (text.isEmpty()) {
            return false;
        }
        if (WOMEN.matcher(text).find()) {
            return true;
        }
        if (ELIGIBLE.matcher(text).find()) {
            return false;
        }
        return OTHER_GROUPS.matcher(text).find();
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
