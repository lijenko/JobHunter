package com.jobhunter.feedback.application;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.account.domain.AppUser;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.feedback.application.FeedbackDtos.FeedbackView;
import com.jobhunter.feedback.application.FeedbackDtos.LabelRequest;
import com.jobhunter.feedback.application.FeedbackDtos.LabeledJob;
import com.jobhunter.feedback.application.FeedbackDtos.RankingQuality;
import com.jobhunter.feedback.domain.UserFeedback;
import com.jobhunter.feedback.infrastructure.UserFeedbackRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.application.MatchingService;
import com.jobhunter.shared.audit.AuditService;
import com.jobhunter.shared.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Feedback do usuário sobre as vagas (Etapa 0 do plano SaaS): forma o conjunto rotulado e mede a
 * qualidade do ranking atual sobre ele. Rotular NÃO esconde nem altera a vaga — é só medição; regras
 * permanentes continuam nas configurações, sob controle do usuário.
 */
@Service
public class FeedbackService {

    /** Tamanho recomendado do conjunto rotulado (plano: 50–100 vagas). */
    public static final int TARGET_LABELS = 60;

    private final UserFeedbackRepository feedback;
    private final JobRepository jobs;
    private final CompanyRepository companies;
    private final AccountService accounts;
    private final MatchingService matching;
    private final AuditService audit;
    private final UserJobScores scores;
    private final FeedbackLearning learning;
    private final FeedbackRecompute recompute;

    public FeedbackService(UserFeedbackRepository feedback, JobRepository jobs, CompanyRepository companies,
                           AccountService accounts, MatchingService matching, AuditService audit, UserJobScores scores,
                           FeedbackLearning learning, FeedbackRecompute recompute) {
        this.learning = learning;
        this.recompute = recompute;
        this.feedback = feedback;
        this.jobs = jobs;
        this.companies = companies;
        this.accounts = accounts;
        this.matching = matching;
        this.audit = audit;
        this.scores = scores;
    }

    @Transactional
    public FeedbackView label(UUID jobId, LabelRequest request) {
        AppUser user = accounts.current();
        Job job = jobs.findById(jobId).orElseThrow(() -> new ResourceNotFoundException("Vaga não encontrada: " + jobId));
        UserJobScores.Snapshot snapshot = scores.of(user, job);
        UserFeedback item = feedback.findByUserIdAndJobId(user.getId(), jobId)
                .orElseGet(() -> new UserFeedback(user.getId(), jobId));
        item.label(request.label(), request.reason(), request.freeText(), job.getTitle(), companyName(job),
                snapshot.score(), snapshot.devsecops(), snapshot.visible(), MatchingService.SCORING_VERSION,
                matching.currentProfile().version());
        feedback.save(item);
        learned(user.getId());
        audit.record("FEEDBACK_" + request.label(), "Job", jobId,
                request.reason() == null ? job.getTitle() : request.reason() + " — " + job.getTitle());
        return view(item, job, snapshot);
    }

    @Transactional
    public void remove(UUID jobId) {
        AppUser user = accounts.current();
        feedback.findByUserIdAndJobId(user.getId(), jobId).ifPresent(feedback::delete);
        learned(user.getId());
    }

    /** O ranking aprende com os rótulos: invalida o que foi aprendido e agenda a reavaliação do usuário. */
    private void learned(UUID userId) {
        learning.invalidate(userId);
        recompute.markChanged(userId);
    }

    /** Características que o sistema aprendeu com os 👍/👎 do usuário (e quantos pontos valem). */
    @Transactional(readOnly = true)
    public List<FeedbackLearning.LearnedFeature> learnedFeatures() {
        return learning.learnedFeatures(accounts.current().getId());
    }

    @Transactional(readOnly = true)
    public List<FeedbackView> list() {
        AppUser user = accounts.current();
        List<UserFeedback> items = feedback.findByUserIdOrderByUpdatedAtDesc(user.getId());
        Map<UUID, Job> stored = jobs.findAllById(items.stream().map(UserFeedback::getJobId).toList()).stream()
                .collect(Collectors.toMap(Job::getId, Function.identity()));
        return items.stream().map(f -> {
            Job job = stored.get(f.getJobId());
            return view(f, job, job == null ? null : scores.of(user, job));
        }).toList();
    }

    /** Rótulos do usuário para as vagas informadas (para marcar os botões no painel). */
    @Transactional(readOnly = true)
    public Map<UUID, UserFeedback.Label> labelsFor(List<UUID> jobIds) {
        AppUser user = accounts.current();
        return feedback.findByUserIdAndJobIdIn(user.getId(), jobIds).stream()
                .collect(Collectors.toMap(UserFeedback::getJobId, UserFeedback::getLabel));
    }

    private record Scored(UserFeedback f, int score, boolean visible, String company) {
    }

    @Transactional(readOnly = true)
    public RankingQuality quality() {
        AppUser user = accounts.current();
        List<UserFeedback> items = feedback.findByUserIdOrderByUpdatedAtDesc(user.getId());
        Map<UUID, Job> stored = jobs.findAllById(items.stream().map(UserFeedback::getJobId).toList()).stream()
                .collect(Collectors.toMap(Job::getId, Function.identity()));

        List<Scored> scored = new ArrayList<>();
        int stale = 0;
        for (UserFeedback f : items) {
            Job job = stored.get(f.getJobId());
            if (job == null) {
                stale++;
                scored.add(new Scored(f, f.getScoreAtLabel() == null ? 0 : f.getScoreAtLabel(), f.isVisibleAtLabel(),
                        f.getCompanyName()));
            } else {
                UserJobScores.Snapshot s = scores.of(user, job);
                scored.add(new Scored(f, s.score() == null ? 0 : s.score(), s.visible(), companyName(job)));
            }
        }
        scored.sort(Comparator.comparingInt(Scored::score).reversed());

        List<Scored> relevant = scored.stream().filter(s -> s.f().getLabel() == UserFeedback.Label.RELEVANT).toList();
        List<Scored> irrelevant = scored.stream().filter(s -> s.f().getLabel() == UserFeedback.Label.IRRELEVANT).toList();
        Function<Scored, LabeledJob> toJob = s -> new LabeledJob(s.f().getJobId(), s.f().getJobTitle(), s.company(),
                s.score(), s.f().getLabel(), s.f().getReason());

        Map<UserFeedback.Reason, Integer> byReason = new EnumMap<>(UserFeedback.Reason.class);
        irrelevant.forEach(s -> {
            if (s.f().getReason() != null) byReason.merge(s.f().getReason(), 1, Integer::sum);
        });

        return new RankingQuality(
                MatchingService.SCORING_VERSION,
                scored.size(), relevant.size(), irrelevant.size(), stale,
                precisionAt(scored, 5), precisionAt(scored, 10), precisionAt(scored, 20),
                pairwise(relevant.stream().mapToInt(Scored::score).toArray(), irrelevant.stream().mapToInt(Scored::score).toArray()),
                mean(relevant.stream().mapToInt(Scored::score).toArray()),
                mean(irrelevant.stream().mapToInt(Scored::score).toArray()),
                byReason,
                relevant.stream().filter(s -> !s.visible()).map(toJob).toList(),
                irrelevant.stream().filter(Scored::visible).map(toJob).toList(),
                scored.stream().limit(10).map(toJob).toList(),
                TARGET_LABELS);
    }

    private static Double precisionAt(List<Scored> sortedDesc, int k) {
        if (sortedDesc.size() < k) return null;
        long hits = sortedDesc.stream().limit(k).filter(s -> s.f().getLabel() == UserFeedback.Label.RELEVANT).count();
        return round((double) hits / k);
    }

    static Double pairwise(int[] relevant, int[] irrelevant) {
        if (relevant.length == 0 || irrelevant.length == 0) return null;
        double wins = 0;
        for (int r : relevant) {
            for (int i : irrelevant) {
                wins += r > i ? 1 : r == i ? 0.5 : 0;
            }
        }
        return round(wins / ((double) relevant.length * irrelevant.length));
    }

    private static Double mean(int[] values) {
        if (values.length == 0) return null;
        double sum = 0;
        for (int v : values) sum += v;
        return round(sum / values.length);
    }

    private static double round(double value) {
        return Math.round(value * 1000) / 1000.0;
    }

    private FeedbackView view(UserFeedback f, Job job, UserJobScores.Snapshot snapshot) {
        return new FeedbackView(f.getJobId(), f.getLabel(), f.getReason(),
                f.getReason() == null ? null : f.getReason().label(), f.getFreeText(), f.getJobTitle(),
                f.getCompanyName(), f.getScoreAtLabel(), f.isVisibleAtLabel(),
                snapshot == null ? null : snapshot.score(), snapshot == null ? null : snapshot.visible(),
                job != null, f.getUpdatedAt());
    }

    private String companyName(Job job) {
        return job.getCompanyId() == null ? null
                : companies.findById(job.getCompanyId()).map(Company::getName).orElse(null);
    }
}
