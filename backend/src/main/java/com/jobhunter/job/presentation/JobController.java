package com.jobhunter.job.presentation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.account.application.AccountService;
import com.jobhunter.account.domain.AppUser;
import com.jobhunter.ai.application.JobAiService;
import com.jobhunter.ai.domain.JobInsight;
import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.feedback.application.FeedbackLearning;
import com.jobhunter.feedback.application.FeedbackService;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobPostingVersionRepository;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.matching.application.MatchingService;
import com.jobhunter.matching.infrastructure.JobMatchRepository;
import com.jobhunter.personalization.application.PersonalizationService;
import com.jobhunter.personalization.domain.UserJobMatch;
import com.jobhunter.personalization.domain.UserJobState;
import com.jobhunter.personalization.infrastructure.UserJobMatchRepository;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import com.jobhunter.preferences.application.JobPreferenceFilter;
import com.jobhunter.preferences.application.UserSettingsService;
import com.jobhunter.salary.application.SalaryEstimation;
import com.jobhunter.salary.application.SalaryEstimator;
import com.jobhunter.shared.audit.AuditService;
import com.jobhunter.shared.exception.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {
    public enum Visibility { VISIBLE, ARCHIVED, DISCARDED, ALL }

    private final JobRepository jobRepository;
    private final CompanyRepository companyRepository;
    private final AuditService audit;
    private final MatchingService matchingService;
    private final JobMatchRepository historyRepository;
    private final JobPostingVersionRepository versionRepository;
    private final ObjectMapper objectMapper;
    private final AccountService accounts;
    private final UserJobMatchRepository matches;
    private final UserJobStateRepository states;
    private final PersonalizationService personalization;
    private final FeedbackService feedback;
    private final JobAiService jobAi;
    private final UserSettingsService settings;
    private final FeedbackLearning learning;
    private final SalaryEstimator salaries;

    public JobController(JobRepository jobRepository, CompanyRepository companyRepository, AuditService audit,
                         MatchingService matchingService, JobMatchRepository historyRepository,
                         JobPostingVersionRepository versionRepository, ObjectMapper objectMapper,
                         AccountService accounts, UserJobMatchRepository matches, UserJobStateRepository states,
                         PersonalizationService personalization,
                         FeedbackService feedback,
                         JobAiService jobAi,
                         UserSettingsService settings,
                         FeedbackLearning learning,
                         SalaryEstimator salaries) {
        this.salaries = salaries;
        this.learning = learning;
        this.feedback = feedback;
        this.jobAi = jobAi;
        this.settings = settings;
        this.jobRepository = jobRepository;
        this.companyRepository = companyRepository;
        this.audit = audit;
        this.matchingService = matchingService;
        this.historyRepository = historyRepository;
        this.versionRepository = versionRepository;
        this.objectMapper = objectMapper;
        this.accounts = accounts;
        this.matches = matches;
        this.states = states;
        this.personalization = personalization;
    }

    @GetMapping
    public Page<JobResponse> list(@RequestParam(name = "visibility", defaultValue = "VISIBLE") Visibility visibility,
                                  @PageableDefault(size = 20, sort = "firstSeenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return toResponsePage(find(visibility, Instant.EPOCH, pageable));
    }

    @GetMapping("/recent")
    public Page<JobResponse> recent(@RequestParam(name = "days", defaultValue = "7") int days,
                                    @RequestParam(name = "visibility", defaultValue = "VISIBLE") Visibility visibility,
                                    @PageableDefault(size = 50, sort = "firstSeenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Instant after = Instant.now().minus(Duration.ofDays(Math.max(1, Math.min(days, 90))));
        return toResponsePage(find(visibility, after, pageable));
    }

    @GetMapping("/search")
    public Page<JobResponse> search(@RequestParam("q") String query,
                                    @PageableDefault(size = 20, sort = "firstSeenAt", direction = Sort.Direction.DESC) Pageable pageable) {
        UUID userId = user().getId();
        return toResponsePage(sortsByScore(pageable)
                ? jobRepository.searchVisibleForUserByScore(userId, query, unsorted(pageable))
                : jobRepository.searchVisibleForUser(userId, query, pageable));
    }

    @GetMapping("/{id}")
    public JobResponse get(@PathVariable UUID id) {
        Job job = findJob(id);
        return toResponsePage(new PageImpl<>(List.of(job))).getContent().get(0);
    }

    @GetMapping("/{id}/evaluation")
    public MatchingService.MatchResult evaluation(@PathVariable UUID id) {
        Job job = findJob(id);
        Company company = job.getCompanyId() == null ? null : companyRepository.findById(job.getCompanyId()).orElse(null);
        var adjustment = learning.adjustmentFor(user().getId(), job);
        return MatchingService.adjusted(matchingService.score(job, company), adjustment.points(), adjustment.notes());
    }

    @GetMapping("/{id}/matches")
    public List<MatchHistoryEntry> matches(@PathVariable UUID id) {
        findJob(id);
        return historyRepository.findByUserIdAndJobIdOrderByCreatedAtDesc(user().getId(), id).stream()
                .map(m -> new MatchHistoryEntry(m.getId(), m.getCreatedAt(), m.getProfileVersion(), m.getScoringVersion(),
                        m.getTotalScore(), m.getDevsecopsScore(), m.getCareerTrack(), m.getOpportunityType(),
                        parse(m.getBreakdown())))
                .toList();
    }

    @GetMapping("/{id}/versions")
    public List<VersionEntry> versions(@PathVariable UUID id) {
        findJob(id);
        return versionRepository.findByJobIdOrderByCapturedAtDesc(id).stream()
                .map(v -> new VersionEntry(v.getId(), v.getCapturedAt(), v.getTitle(), v.getLocation(), v.getDescription()))
                .toList();
    }

    public enum RadarWindow { COLLECTED_TODAY, PUBLISHED_TODAY, WEEK }

    private static final ZoneId RADAR_ZONE = ZoneId.of("America/Sao_Paulo");

    @GetMapping("/radar")
    public List<JobResponse> radar(@RequestParam(name = "window", defaultValue = "WEEK") RadarWindow window,
                                   @RequestParam(name = "limit", defaultValue = "10") int limit,
                                   @RequestParam(name = "unseenOnly", defaultValue = "false") boolean unseenOnly,
                                   @RequestParam(name = "company", required = false) String company) {
        LocalDate today = LocalDate.now(RADAR_ZONE);
        Instant startOfToday = today.atStartOfDay(RADAR_ZONE).toInstant();
        Instant after = switch (window) {
            case COLLECTED_TODAY -> startOfToday;
            case PUBLISHED_TODAY -> Instant.now().minus(Duration.ofDays(3));
            case WEEK -> Instant.now().minus(Duration.ofDays(7));
        };
        UUID userId = user().getId();
        Page<Job> candidates;
        String companyQuery = foldForSearch(company);
        if (companyQuery.isEmpty()) {
            candidates = jobRepository.findVisibleForUserByScore(userId, after, PageRequest.of(0, 300));
        } else {
            Set<UUID> companyIds = companyRepository.findAll().stream()
                    .filter(c -> foldForSearch(c.getName()).contains(companyQuery))
                    .map(Company::getId)
                    .collect(Collectors.toSet());
            if (companyIds.isEmpty()) {
                return List.of();
            }
            candidates = jobRepository.findVisibleForUserByScoreInCompanies(userId, after, companyIds, PageRequest.of(0, 300));
        }
        return toResponsePage(candidates).getContent().stream()
                .filter(j -> j.closedAt() == null)
                .filter(j -> window != RadarWindow.PUBLISHED_TODAY || publishedOn(j.publishedAt(), today))
                .filter(j -> !unseenOnly || j.seenAt() == null)
                .limit(Math.max(1, Math.min(limit, 50)))
                .toList();
    }

    static boolean publishedOn(Instant publishedAt, LocalDate day) {
        if (publishedAt == null) {
            return false;
        }
        if (publishedAt.atZone(RADAR_ZONE).toLocalDate().equals(day)) {
            return true;
        }
        ZonedDateTime utc = publishedAt.atZone(ZoneOffset.UTC);
        return utc.toLocalTime().equals(LocalTime.MIDNIGHT) && utc.toLocalDate().equals(day);
    }

    public record JobDetail(JobResponse job, String description, MatchingService.MatchResult evaluation,
                            String feedbackLabel, JobInsight ai, boolean aiEnabled,
                            SalaryEstimation.Estimate salary) {
    }

    @GetMapping("/{id}/detail")
    public JobDetail detail(@PathVariable UUID id) {
        Job job = findJob(id);
        var label = feedback.labelsFor(List.of(id)).get(id);
        return new JobDetail(get(id), job.getDescription(), evaluation(id), label != null ? label.name() : null,
                job.insight(), jobAi.status().enabled(), salaries.estimate(job));
    }

    @PostMapping("/{id}/ai-analyze")
    public JobDetail analyzeWithAi(@PathVariable UUID id) {
        findJob(id);
        jobAi.analyze(id);
        return detail(id);
    }

    @PostMapping("/{id}/seen")
    @Transactional
    public JobResponse seen(@PathVariable UUID id) {
        return touchState(id, UserJobState::markSeen);
    }

    @PostMapping("/{id}/apply-click")
    @Transactional
    public JobResponse applyClick(@PathVariable UUID id) {
        return touchState(id, UserJobState::markApplyClicked);
    }

    private JobResponse touchState(UUID jobId, Consumer<UserJobState> change) {
        findJob(jobId);
        UUID userId = user().getId();
        UserJobState state = states.findByUserIdAndJobId(userId, jobId).orElseGet(() -> new UserJobState(userId, jobId));
        change.accept(state);
        states.save(state);
        return get(jobId);
    }

    @PostMapping("/{id}/favorite")
    @Transactional
    public JobResponse favorite(@PathVariable UUID id) {
        return changeState(id, s -> s.setFavorite(true), "JOB_FAVORITED");
    }

    @DeleteMapping("/{id}/favorite")
    @Transactional
    public JobResponse unfavorite(@PathVariable UUID id) {
        return changeState(id, s -> s.setFavorite(false), "JOB_UNFAVORITED");
    }

    @PostMapping("/{id}/discard")
    @Transactional
    public JobResponse discard(@PathVariable UUID id) {
        return changeState(id, s -> s.setDiscarded(true), "JOB_DISCARDED");
    }

    @DeleteMapping("/{id}/discard")
    @Transactional
    public JobResponse restore(@PathVariable UUID id) {
        return changeState(id, s -> s.setDiscarded(false), "JOB_RESTORED");
    }

    public record MatchHistoryEntry(UUID id, Instant createdAt, int profileVersion, String scoringVersion,
                                    int totalScore, Integer devsecopsScore, String careerTrack,
                                    String opportunityType, JsonNode breakdown) {
    }

    public record VersionEntry(UUID id, Instant capturedAt, String title, String location, String description) {
    }

    private JobResponse changeState(UUID jobId, Consumer<UserJobState> change, String action) {
        Job job = findJob(jobId);
        AppUser user = user();
        UserJobState state = states.findByUserIdAndJobId(user.getId(), jobId)
                .orElseGet(() -> new UserJobState(user.getId(), jobId));
        change.accept(state);
        states.save(state);
        personalization.evaluateForUser(user.getId(), job);
        audit.record(action, "Job", jobId, job.getTitle());
        return get(jobId);
    }

    private Page<Job> find(Visibility visibility, Instant after, Pageable pageable) {
        UUID userId = user().getId();
        boolean byScore = sortsByScore(pageable);
        return switch (visibility) {
            case VISIBLE -> byScore ? jobRepository.findVisibleForUserByScore(userId, after, unsorted(pageable))
                    : jobRepository.findVisibleForUser(userId, after, pageable);
            case ARCHIVED -> byScore ? jobRepository.findHiddenForUserByScore(userId, after, unsorted(pageable))
                    : jobRepository.findHiddenForUser(userId, after, pageable);
            case DISCARDED -> jobRepository.findDiscardedForUser(userId, after, byScore ? byFirstSeen(pageable) : pageable);
            case ALL -> jobRepository.findByFirstSeenAtAfter(after, byScore ? byFirstSeen(pageable) : pageable);
        };
    }

    private static boolean sortsByScore(Pageable pageable) {
        return pageable.getSort().stream().anyMatch(o -> "matchScore".equals(o.getProperty()) || "score".equals(o.getProperty()));
    }

    private static Pageable unsorted(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
    }

    private static Pageable byFirstSeen(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "firstSeenAt"));
    }

    private AppUser user() {
        return accounts.current();
    }

    static String foldForSearch(String text) {
        if (text == null) return "";
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private Job findJob(UUID id) {
        return jobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vaga não encontrada: " + id));
    }

    private Page<JobResponse> toResponsePage(Page<Job> page) {
        UUID userId = user().getId();
        List<UUID> jobIds = page.getContent().stream().map(Job::getId).toList();
        Set<UUID> companyIds = page.getContent().stream().map(Job::getCompanyId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> names = companyIds.isEmpty() ? Map.of()
                : companyRepository.findAllById(companyIds).stream()
                .collect(Collectors.toMap(Company::getId, Company::getName, (a, b) -> a));
        Map<UUID, UserJobMatch> userMatches = jobIds.isEmpty() ? Map.of()
                : matches.findByUserIdAndJobIdIn(userId, jobIds).stream()
                .collect(Collectors.toMap(UserJobMatch::getJobId, Function.identity()));
        Map<UUID, UserJobState> userStates = jobIds.isEmpty() ? Map.of()
                : states.findByUserIdAndJobIdIn(userId, jobIds).stream()
                .collect(Collectors.toMap(UserJobState::getJobId, Function.identity()));
        boolean anyUnmatched = page.getContent().stream().anyMatch(j -> !userMatches.containsKey(j.getId()));
        var prefs = anyUnmatched ? settings.preferencesFor(userId) : null;
        return page.map(job -> {
            UserJobMatch match = userMatches.get(job.getId());
            String reason = match == null && prefs != null
                    ? JobPreferenceFilter
                            .hardRules(job, names.get(job.getCompanyId()), prefs).reason()
                    : null;
            String estimate = null;
            if (job.getSalaryMin() == null) {
                var e = salaries.estimate(job);
                if (e.status() == SalaryEstimation.Status.ESTIMATED) {
                    estimate = "R$ " + String.format(Locale.forLanguageTag("pt-BR"), "%,d–%,d", e.marketMin(), e.marketMax());
                }
            }
            return JobResponse.of(job, names.get(job.getCompanyId()), match, userStates.get(job.getId()), reason, estimate);
        });
    }

    private JsonNode parse(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }
}