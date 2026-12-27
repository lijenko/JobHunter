package com.jobhunter.company.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

@Service
public class CompanyClassifier {
    private static final Logger log = LoggerFactory.getLogger(CompanyClassifier.class);
    static final String RESOURCE = "company-classification.csv";

    public enum Tier {
        ALTA(1, "alta"), MEDIA(2, "média");

        private final int priority;
        private final String label;

        Tier(int priority, String label) {
            this.priority = priority;
            this.label = label;
        }

        public int priority() { return priority; }
        public String label() { return label; }
    }

    public enum Size {
        GRANDE("grande porte"), MEDIO("médio porte");

        private final String label;

        Size(String label) { this.label = label; }

        public String label() { return label; }
    }

    public record Entry(String name, Tier tier, Size size, String segment, List<String> terms) {
    }

    private final CompanyRepository companies;
    private final List<Entry> entries;

    @Autowired
    public CompanyClassifier(CompanyRepository companies) {
        this(companies, load(new ClassPathResource(RESOURCE)));
    }

    CompanyClassifier(CompanyRepository companies, List<Entry> entries) {
        this.companies = companies;
        this.entries = List.copyOf(entries);
    }

    public List<Entry> entries() {
        return entries;
    }

    public Optional<Entry> classify(String companyName) {
        String haystack = " " + fold(companyName) + " ";
        if (haystack.isBlank()) return Optional.empty();
        Entry best = null;
        int bestLength = 0;
        for (Entry entry : entries) {
            for (String term : entry.terms()) {
                if (term.length() > bestLength && haystack.contains(" " + term + " ")) {
                    best = entry;
                    bestLength = term.length();
                }
            }
        }
        return Optional.ofNullable(best);
    }

    public boolean apply(Company company) {
        if (company == null || "AGGREGATOR".equalsIgnoreCase(company.getCategory())) {
            return false;
        }
        Optional<Entry> found = classify(company.getName());
        if (found.isPresent()) {
            Entry e = found.get();
            boolean changed = company.getPriority() != e.tier().priority()
                    || !Objects.equals(company.getSizeTier(), e.size().name())
                    || !Objects.equals(company.getSegment(), e.segment());
            if (changed) {
                company.setPriority(e.tier().priority());
                company.setSizeTier(e.size().name());
                company.setSegment(e.segment());
            }
            return changed;
        }
        if (company.getSizeTier() != null) {
            company.setSizeTier(null);
            company.setSegment(null);
            company.setPriority(3);
            return true;
        }
        return false;
    }

    @Transactional
    public int applyToAll() {
        int changed = 0;
        for (Company company : companies.findAll()) {
            if (apply(company)) {
                companies.save(company);
                changed++;
                log.debug("Empresa classificada: {} → prioridade {}, {}, {}", company.getName(),
                        company.getPriority(), company.getSizeTier(), company.getSegment());
            }
        }
        return changed;
    }

    public static String describe(Company company) {
        if (company == null || company.getSizeTier() == null) return null;
        StringBuilder sb = new StringBuilder();
        try {
            sb.append(Size.valueOf(company.getSizeTier()).label());
        } catch (IllegalArgumentException e) {
            sb.append(company.getSizeTier().toLowerCase(Locale.ROOT));
        }
        if (company.getSegment() != null && !company.getSegment().isBlank()) {
            sb.append(" · ").append(company.getSegment());
        }
        if (company.getPriority() == Tier.ALTA.priority()) sb.append(" · prioridade alta");
        else if (company.getPriority() == Tier.MEDIA.priority()) sb.append(" · prioridade média");
        return sb.toString();
    }

    static String fold(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9&]+", " ")
                .trim();
    }

    static List<Entry> load(Resource resource) {
        List<Entry> out = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            int number = 0;
            while ((line = reader.readLine()) != null) {
                number++;
                parse(line, number).ifPresent(out::add);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível ler " + RESOURCE, e);
        }
        return out;
    }

    static Optional<Entry> parse(String line, int number) {
        String trimmed = line.strip();
        if (trimmed.isEmpty() || trimmed.startsWith("#")) return Optional.empty();
        String[] cols = trimmed.split(";", -1);
        if (cols.length < 4) {
            log.warn("{} linha {} ignorada (esperado prioridade;porte;segmento;nome;apelidos): {}", RESOURCE, number, line);
            return Optional.empty();
        }
        try {
            Tier tier = Tier.valueOf(cols[0].strip().toUpperCase(Locale.ROOT));
            Size size = Size.valueOf(cols[1].strip().toUpperCase(Locale.ROOT));
            String segment = cols[2].strip();
            String name = cols[3].strip();
            List<String> terms = new ArrayList<>();
            terms.add(fold(name));
            if (cols.length > 4) {
                for (String alias : cols[4].split("\\|")) {
                    String folded = fold(alias);
                    if (!folded.isEmpty() && !terms.contains(folded)) terms.add(folded);
                }
            }
            return Optional.of(new Entry(name, tier, size, segment.isEmpty() ? null : segment, List.copyOf(terms)));
        } catch (IllegalArgumentException e) {
            log.warn("{} linha {} ignorada (prioridade ALTA|MEDIA, porte GRANDE|MEDIO): {}", RESOURCE, number, line);
            return Optional.empty();
        }
    }
}

