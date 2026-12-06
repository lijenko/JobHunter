package com.jobhunter.feedback.application;

import com.jobhunter.ai.domain.JobInsight;
import com.jobhunter.feedback.domain.UserFeedback;
import com.jobhunter.feedback.infrastructure.UserFeedbackRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.domain.CareerTrack;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Aprende com os 👍/👎 do usuário, com cautela: só padrões que se repetem (2+ sinais na mesma direção)
 * viram ajuste, cada característica vale no máximo ±(12/6) pontos e o total fica entre −15 e +8. O motivo do 👎
 * decide o que aprender (rejeitar por "local" não pune a empresa nem a área — isso é papel das regras).
 * A vaga rotulada não influencia a própria nota (leave-one-out), para a medição de qualidade continuar honesta.
 */
@Service
public class FeedbackLearning {

    static final int MIN_SIGNALS = 2;
    static final int POINTS_PER_SIGNAL = 3;
    static final int FEATURE_MIN = -12;
    static final int FEATURE_MAX = 6;
    static final int TOTAL_MIN = -15;
    static final int TOTAL_MAX = 8;

    /** Motivos de 👎 que dizem algo sobre a área/tipo da vaga ou a empresa; os demais são papel das regras. */
    private static final Set<UserFeedback.Reason> ABOUT_CAREER = EnumSet.of(UserFeedback.Reason.CAREER,
            UserFeedback.Reason.OPERATIONAL, UserFeedback.Reason.TECH_STACK, UserFeedback.Reason.OTHER);

    private final UserFeedbackRepository feedback;
    private final JobRepository jobs;
    private final Map<UUID, Learned> cache = new ConcurrentHashMap<>();

    public FeedbackLearning(UserFeedbackRepository feedback, JobRepository jobs) {
        this.feedback = feedback;
        this.jobs = jobs;
    }

    /** Uma característica da vaga que o usuário aprovou/rejeitou de forma consistente. */
    public record LearnedFeature(String key, String label, int relevant, int irrelevant, int points) {
    }

    public record Adjustment(int points, List<String> notes) {
        static final Adjustment NONE = new Adjustment(0, List.of());
    }

    /** Sinal de um rótulo sobre uma característica. */
    private record Signal(UUID jobId, boolean relevant) {
    }

    private record Learned(Map<String, List<Signal>> signals, Map<String, String> labels) {
    }

    /** Ajuste da nota desta vaga para o usuário (sem contar o rótulo da própria vaga). */
    public Adjustment adjustmentFor(UUID userId, Job job) {
        Learned learned = learned(userId);
        if (learned.signals().isEmpty()) {
            return Adjustment.NONE;
        }
        int total = 0;
        List<String> notes = new ArrayList<>();
        for (String key : features(job, null, true)) {
            List<Signal> signals = learned.signals().get(key);
            if (signals == null) continue;
            int relevant = 0, irrelevant = 0;
            for (Signal s : signals) {
                if (s.jobId().equals(job.getId())) continue; // leave-one-out
                if (s.relevant()) relevant++; else irrelevant++;
            }
            int points = points(relevant, irrelevant);
            if (points == 0) continue;
            total += points;
            String label = learned.labels().getOrDefault(key, key);
            notes.add((points > 0 ? "+" : "") + points + " pelo seu feedback: você "
                    + (points > 0 ? "aprovou " + relevant : "rejeitou " + irrelevant) + " vaga(s) " + label);
        }
        total = Math.max(TOTAL_MIN, Math.min(TOTAL_MAX, total));
        return total == 0 ? Adjustment.NONE : new Adjustment(total, notes);
    }

    /** O que já foi aprendido (para mostrar ao usuário). */
    public List<LearnedFeature> learnedFeatures(UUID userId) {
        Learned learned = learned(userId);
        List<LearnedFeature> out = new ArrayList<>();
        learned.signals().forEach((key, signals) -> {
            int relevant = (int) signals.stream().filter(Signal::relevant).count();
            int irrelevant = signals.size() - relevant;
            out.add(new LearnedFeature(key, learned.labels().getOrDefault(key, key), relevant, irrelevant,
                    points(relevant, irrelevant)));
        });
        out.sort((a, b) -> Integer.compare(Math.abs(b.points()), Math.abs(a.points())));
        return out;
    }

    /** Rótulos mudaram: aprende de novo na próxima consulta. */
    public void invalidate(UUID userId) {
        cache.remove(userId);
    }

    static int points(int relevant, int irrelevant) {
        int net = relevant - irrelevant;
        if (relevant + irrelevant < MIN_SIGNALS || Math.abs(net) < MIN_SIGNALS) {
            return 0;
        }
        return Math.max(FEATURE_MIN, Math.min(FEATURE_MAX, net * POINTS_PER_SIGNAL));
    }

    private Learned learned(UUID userId) {
        return cache.computeIfAbsent(userId, this::learn);
    }

    private Learned learn(UUID userId) {
        List<UserFeedback> labels = feedback.findByUserIdOrderByUpdatedAtDesc(userId);
        Map<UUID, Job> labeledJobs = jobs.findAllById(labels.stream().map(UserFeedback::getJobId).toList()).stream()
                .collect(Collectors.toMap(Job::getId, Function.identity()));
        Map<String, List<Signal>> signals = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        for (UserFeedback f : labels) {
            Job job = labeledJobs.get(f.getJobId());
            if (job == null) continue;
            boolean relevant = f.getLabel() == UserFeedback.Label.RELEVANT;
            Set<String> keys = relevant ? features(job, null, true) : features(job, f.getReason(), false);
            for (String key : keys) {
                signals.computeIfAbsent(key, k -> new ArrayList<>()).add(new Signal(job.getId(), relevant));
                names.putIfAbsent(key, label(key, f.getCompanyName()));
            }
        }
        return new Learned(signals, names);
    }

    /**
     * Características da vaga. Para um 👎, só as ligadas ao motivo: empresa (motivo "empresa"); área, tipo de
     * trabalho e programa (motivos de carreira/operacional/tecnologias/outro, ou sem motivo).
     */
    static Set<String> features(Job job, UserFeedback.Reason reason, boolean all) {
        Set<String> keys = new LinkedHashSet<>();
        boolean career = all || reason == null || ABOUT_CAREER.contains(reason);
        boolean company = all || reason == UserFeedback.Reason.COMPANY;
        if (career && job.getCareerTrack() != null) {
            keys.add("track:" + job.getCareerTrack());
        }
        if (career && ("OPERATIONAL".equals(job.getOpportunityType()) || "ENGINEERING".equals(job.getOpportunityType()))) {
            keys.add("type:" + job.getOpportunityType());
        }
        if (career) {
            JobInsight ai = job.insight();
            if (ai != null && ai.programType() != JobInsight.ProgramType.NONE) {
                keys.add("program:" + ai.programType());
            }
        }
        if (company && job.getCompanyId() != null) {
            keys.add("company:" + job.getCompanyId());
        }
        return keys;
    }

    private static String label(String key, String companyName) {
        String value = key.substring(key.indexOf(':') + 1);
        if (key.startsWith("track:")) {
            try {
                return "da área " + CareerTrack.valueOf(value).label();
            } catch (IllegalArgumentException e) {
                return "da área " + value;
            }
        }
        if (key.startsWith("type:")) {
            return "OPERATIONAL".equals(value) ? "operacionais/de suporte" : "de engenharia";
        }
        if (key.startsWith("program:")) {
            return switch (value) {
                case "RESEARCH_GRANT" -> "de bolsa de pesquisa";
                case "TRAINEE" -> "de trainee";
                case "INTERNSHIP" -> "de estágio";
                case "APPRENTICE" -> "de jovem aprendiz";
                default -> value;
            };
        }
        return "da empresa " + (companyName != null ? companyName : "");
    }
}
