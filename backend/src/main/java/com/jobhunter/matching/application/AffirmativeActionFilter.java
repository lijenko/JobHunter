package com.jobhunter.matching.application;

import com.jobhunter.matching.domain.AffirmativeGroup;

import java.text.Normalizer;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AffirmativeActionFilter {
    public static final Set<AffirmativeGroup> DEFAULT_ELIGIBLE = EnumSet.of(AffirmativeGroup.BLACK_BROWN);

    private static final Map<AffirmativeGroup, Pattern> GROUPS = new EnumMap<>(AffirmativeGroup.class);

    static {
        GROUPS.put(AffirmativeGroup.WOMEN, Pattern.compile("\\b(mulher\\w*|women|female|feminin\\w*)\\b"));
        GROUPS.put(AffirmativeGroup.BLACK_BROWN, Pattern.compile("\\b(negr[oa]s?|pret[oa]s?|pard[oa]s?|black)\\b"));
        GROUPS.put(AffirmativeGroup.PCD, Pattern.compile("\\b(pcds?|deficien\\w*|disabilit\\w*|disabled)\\b"));
        GROUPS.put(AffirmativeGroup.LGBTQIA, Pattern.compile("\\blgbt\\w*"));
        GROUPS.put(AffirmativeGroup.TRANS, Pattern.compile("\\b(trans|transgener\\w*)\\b"));
        GROUPS.put(AffirmativeGroup.INDIGENOUS, Pattern.compile("\\bindigen\\w*"));
        GROUPS.put(AffirmativeGroup.FIFTY_PLUS, Pattern.compile("\\b(50|60)\\s?\\+"));
        GROUPS.put(AffirmativeGroup.REFUGEES, Pattern.compile("\\brefugiad\\w*"));
        GROUPS.put(AffirmativeGroup.NEURODIVERGENT, Pattern.compile("\\b(neurodivergen\\w*|autis\\w*)"));
    }

    private static final Pattern EXCLUSIVITY_MARKER = Pattern.compile(
            "\\b(exclusiv\\w*|afirmativ\\w*|affirmative|destinad\\w*|reservad\\w*)\\b");
    private static final Pattern NOT_EXCLUSIVE = Pattern.compile(
            "\\b(tambem|also|inclusive|preferencial\\w*|preferably|preference)\\b");
    private static final Pattern TITLE_OPEN_TO_ALL = Pattern.compile("\\b(tambem|also|inclusive)\\b");
    private static final Pattern NEGATION = Pattern.compile("\\b(nao|not|or not|ou nao)\\b");
    private static final Pattern VACANCY_CONTEXT = Pattern.compile(
            "\\b(vaga|processo seletivo|selecao|oportunidade|posicao|cargo|position|role|job|opening)\\b");
    private static final int DESCRIPTION_WINDOW = 90;

    private AffirmativeActionFilter() {
    }

    public static Set<AffirmativeGroup> detect(String title, String description) {
        Set<AffirmativeGroup> groups = EnumSet.noneOf(AffirmativeGroup.class);
        String normalizedTitle = normalize(title);
        if (!TITLE_OPEN_TO_ALL.matcher(normalizedTitle).find()) {
            groups.addAll(groupsIn(normalizedTitle));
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
            if (NOT_EXCLUSIVE.matcher(lead).find() || NEGATION.matcher(window.substring(0, group)).find()) {
                continue;
            }
            if (!VACANCY_CONTEXT.matcher(lead).find()) {
                continue;
            }
            groups.addAll(groupsIn(window));
        }
        return groups;
    }

    public static boolean isEligible(Set<AffirmativeGroup> vacancyGroups, Set<AffirmativeGroup> eligible) {
        if (vacancyGroups.isEmpty()) {
            return true;
        }
        if (vacancyGroups.contains(AffirmativeGroup.WOMEN) && !eligible.contains(AffirmativeGroup.WOMEN)) {
            return false;
        }
        Set<AffirmativeGroup> others = EnumSet.copyOf(vacancyGroups);
        others.remove(AffirmativeGroup.WOMEN);
        return others.isEmpty() || others.stream().anyMatch(eligible::contains);
    }

    public static boolean isRestrictedToIneligibleGroup(String title, String description) {
        return !isEligible(detect(title, description), DEFAULT_ELIGIBLE);
    }

    private static Set<AffirmativeGroup> groupsIn(String text) {
        Set<AffirmativeGroup> found = EnumSet.noneOf(AffirmativeGroup.class);
        GROUPS.forEach((group, pattern) -> {
            if (pattern.matcher(text).find()) {
                found.add(group);
            }
        });
        return found;
    }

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
        for (Pattern p : GROUPS.values()) {
            Matcher m = p.matcher(window);
            if (m.find() && (first < 0 || m.start() < first)) {
                first = m.start();
            }
        }
        return first;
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