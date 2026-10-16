package com.jobhunter.notification.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.notification.domain.Notification;
import com.jobhunter.notification.infrastructure.NotificationRepository;
import com.jobhunter.personalization.domain.UserJobMatch;
import com.jobhunter.personalization.domain.UserJobState;
import com.jobhunter.personalization.infrastructure.UserJobMatchRepository;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import com.jobhunter.preferences.domain.UserSettings;
import com.jobhunter.preferences.infrastructure.UserSettingsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Resumo diário individual: no horário escolhido pelo usuário, as melhores vagas visíveis para ele que
 * chegaram desde o último resumo (no máximo 24 h), ainda abertas e que ele não abriu. Um por dia e canal.
 */
@Service
public class DigestService {

    private static final Logger log = LoggerFactory.getLogger(DigestService.class);
    static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    static final int SIZE = 5;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM").withZone(ZONE);

    private final UserSettingsRepository settings;
    private final JobRepository jobs;
    private final CompanyRepository companies;
    private final UserJobMatchRepository matches;
    private final UserJobStateRepository states;
    private final NotificationRepository notifications;
    private final NotificationChannels channels;
    private final String appBaseUrl;
    private final com.jobhunter.salary.application.SalaryEstimator salaries;

    public DigestService(UserSettingsRepository settings, JobRepository jobs, CompanyRepository companies,
                         UserJobMatchRepository matches, UserJobStateRepository states,
                         NotificationRepository notifications, NotificationChannels channels,
                         @Value("${job-hunter.auth.app-base-url:http://localhost:8080}") String appBaseUrl,
                         com.jobhunter.salary.application.SalaryEstimator salaries) {
        this.salaries = salaries;
        this.settings = settings;
        this.jobs = jobs;
        this.companies = companies;
        this.matches = matches;
        this.states = states;
        this.notifications = notifications;
        this.channels = channels;
        this.appBaseUrl = appBaseUrl.replaceAll("/+$", "");
    }

    @Scheduled(cron = "0 2 * * * *", zone = "America/Sao_Paulo")
    public void run() {
        int sent = sendDue(Instant.now());
        if (sent > 0) {
            log.info("Resumo diário enfileirado para {} usuário(s)", sent);
        }
    }

    /** Enfileira o resumo de quem escolheu a hora atual. @return quantos resumos foram enfileirados */
    @Transactional
    public int sendDue(Instant now) {
        int hour = now.atZone(ZONE).getHour();
        int sent = 0;
        for (UserSettings s : settings.findByDigestEnabledTrueAndDigestHour(hour)) {
            if (sendFor(s, now)) {
                sent++;
            }
        }
        return sent;
    }

    boolean sendFor(UserSettings s, Instant now) {
        UUID userId = s.getUserId();
        LocalDate today = now.atZone(ZONE).toLocalDate();
        if (s.getLastDigestAt() != null && !s.getLastDigestAt().atZone(ZONE).toLocalDate().isBefore(today)) {
            return false;
        }
        String channel = channels.digestChannel(userId);
        if (channel == null || notifications.existsByDedupeKey(Notification.digestKey(userId, channel, today))) {
            return false;
        }
        Instant dayAgo = now.minus(Duration.ofHours(24));
        Instant after = s.getLastDigestAt() != null && s.getLastDigestAt().isAfter(dayAgo) ? s.getLastDigestAt() : dayAgo;

        List<Job> candidates = jobs.findVisibleForUserByScore(userId, after, PageRequest.of(0, 30)).getContent();
        List<UUID> ids = candidates.stream().map(Job::getId).toList();
        Map<UUID, UserJobState> stateByJob = ids.isEmpty() ? Map.of()
                : states.findByUserIdAndJobIdIn(userId, ids).stream()
                .collect(Collectors.toMap(UserJobState::getJobId, Function.identity()));
        List<Job> top = candidates.stream()
                .filter(j -> j.getClosedAt() == null)
                .filter(j -> stateByJob.get(j.getId()) == null || stateByJob.get(j.getId()).getSeenAt() == null)
                .limit(SIZE)
                .toList();

        s.markDigestSent(now);
        settings.save(s);
        if (top.isEmpty()) {
            return false;
        }
        Map<UUID, Integer> scores = matches.findByUserIdAndJobIdIn(userId, top.stream().map(Job::getId).toList())
                .stream().collect(Collectors.toMap(UserJobMatch::getJobId, UserJobMatch::getScore));
        Set<UUID> companyIds = top.stream().map(Job::getCompanyId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> names = companies.findAllById(companyIds).stream()
                .collect(Collectors.toMap(Company::getId, Company::getName, (a, b) -> a));

        notifications.save(Notification.digest(userId, channel, today, message(top, scores, names, today)));
        return true;
    }

    String message(List<Job> top, Map<UUID, Integer> scores, Map<UUID, String> names, LocalDate today) {
        StringBuilder sb = new StringBuilder("☀️ Seu radar de hoje — ")
                .append(top.size()).append(top.size() == 1 ? " vaga nova\n" : " vagas novas\n");
        int i = 1;
        for (Job job : top) {
            sb.append("\n").append(i++).append(". ").append(scores.getOrDefault(job.getId(), 0)).append("/100 · ")
                    .append(job.getTitle()).append(" — ").append(names.getOrDefault(job.getCompanyId(), "—")).append("\n");
            if (job.getLocation() != null && !job.getLocation().isBlank()) {
                sb.append("   📍 ").append(job.getLocation()).append("\n");
            }
            if (job.getSalaryMin() != null) {
                sb.append("   💰 ").append(job.getSalaryInfo() != null ? job.getSalaryInfo()
                        : "R$ " + job.getSalaryMin()).append("\n");
            } else {
                var estimate = salaries.estimate(job);
                if (estimate.status() == com.jobhunter.salary.application.SalaryEstimation.Status.ESTIMATED) {
                    sb.append("   💰 ").append(estimate.shortLabel()).append("\n");
                }
            }
            sb.append("   🗓 ").append(job.getPublishedAt() != null
                    ? "publicada " + DAY.format(job.getPublishedAt())
                    : "publicação não informada").append(" · coletada ").append(DAY.format(job.getFirstSeenAt())).append("\n");
            sb.append("   🔗 ").append(job.getApplyUrl()).append("\n");
        }
        sb.append("\nVer o radar completo: ").append(appBaseUrl).append("/app/#/radar");
        return sb.toString();
    }
}
