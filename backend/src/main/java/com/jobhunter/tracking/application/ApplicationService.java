package com.jobhunter.tracking.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import com.jobhunter.personalization.application.PersonalizationService;
import com.jobhunter.personalization.domain.UserJobMatch;
import com.jobhunter.personalization.domain.UserJobState;
import com.jobhunter.personalization.infrastructure.UserJobMatchRepository;
import com.jobhunter.personalization.infrastructure.UserJobStateRepository;
import com.jobhunter.shared.audit.AuditService;
import com.jobhunter.shared.exception.ResourceNotFoundException;
import com.jobhunter.tracking.application.ApplicationDtos.ApplicationUpdate;
import com.jobhunter.tracking.application.ApplicationDtos.ApplicationView;
import com.jobhunter.tracking.application.ApplicationDtos.BoardColumn;
import com.jobhunter.tracking.application.ApplicationDtos.EventView;
import com.jobhunter.tracking.application.ApplicationDtos.FromJobRequest;
import com.jobhunter.tracking.application.ApplicationDtos.ManualApplicationRequest;
import com.jobhunter.tracking.application.ApplicationDtos.StatusChange;
import com.jobhunter.tracking.domain.ApplicationEvent;
import com.jobhunter.tracking.domain.ApplicationStatus;
import com.jobhunter.tracking.domain.JobApplication;
import com.jobhunter.tracking.infrastructure.ApplicationEventRepository;
import com.jobhunter.tracking.infrastructure.JobApplicationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Acompanhamento de candidaturas (Kanban). Apenas REGISTRA o que o usuário fez: a aplicação nunca
 * envia candidaturas por conta própria. Cada mudança relevante vira um evento na linha do tempo.
 */
@Service
public class ApplicationService {

    private final JobApplicationRepository applications;
    private final ApplicationEventRepository events;
    private final JobRepository jobs;
    private final CompanyRepository companies;
    private final AuditService audit;
    private final com.jobhunter.account.application.AccountService accounts;
    private final UserJobStateRepository states;
    private final UserJobMatchRepository matches;
    private final PersonalizationService personalization;

    public ApplicationService(JobApplicationRepository applications, ApplicationEventRepository events,
                              JobRepository jobs, CompanyRepository companies, AuditService audit,
                              com.jobhunter.account.application.AccountService accounts, UserJobStateRepository states,
                              UserJobMatchRepository matches, PersonalizationService personalization) {
        this.applications = applications;
        this.events = events;
        this.jobs = jobs;
        this.companies = companies;
        this.audit = audit;
        this.accounts = accounts;
        this.states = states;
        this.matches = matches;
        this.personalization = personalization;
    }

    @Transactional(readOnly = true)
    public List<ApplicationView> list() {
        return views(applications.findByUserIdOrderByUpdatedAtDesc(accounts.current().getId()));
    }

    /** Colunas do Kanban na ordem do funil, inclusive as vazias. */
    @Transactional(readOnly = true)
    public List<BoardColumn> board() {
        Map<ApplicationStatus, List<ApplicationView>> byStatus = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationView view : list()) {
            byStatus.computeIfAbsent(view.status(), s -> new ArrayList<>()).add(view);
        }
        List<BoardColumn> columns = new ArrayList<>();
        for (ApplicationStatus status : ApplicationStatus.values()) {
            columns.add(new BoardColumn(status, status.label(), byStatus.getOrDefault(status, List.of())));
        }
        return columns;
    }

    @Transactional(readOnly = true)
    public ApplicationView get(UUID id) {
        return views(List.of(find(id))).get(0);
    }

    @Transactional(readOnly = true)
    public Optional<ApplicationView> findByJob(UUID jobId) {
        return applications.findFirstByUserIdAndJobId(accounts.current().getId(), jobId).map(a -> views(List.of(a)).get(0));
    }

    /** Cria a candidatura a partir de uma vaga coletada. Idempotente: se já existir, devolve a atual. */
    @Transactional
    public ApplicationView createFromJob(UUID jobId, FromJobRequest request) {
        UUID userId = accounts.current().getId();
        Optional<JobApplication> existing = applications.findFirstByUserIdAndJobId(userId, jobId);
        if (existing.isPresent()) {
            return views(List.of(existing.get())).get(0);
        }
        Job job = jobs.findById(jobId).orElseThrow(() -> new ResourceNotFoundException("Vaga não encontrada: " + jobId));
        String company = companies.findById(job.getCompanyId()).map(Company::getName).orElse("—");
        JobApplication application = new JobApplication(job.getId(), company, job.getTitle(), job.getApplyUrl());
        application.setUserId(userId);
        ApplicationStatus status = request == null || request.status() == null ? ApplicationStatus.SAVED : request.status();
        application.moveTo(status);
        if (request != null && request.notes() != null && !request.notes().isBlank()) {
            application.setNotes(request.notes());
        }
        applications.save(application);
        // Vaga com candidatura volta a ficar visível para o usuário (e nunca é removida pela retenção)
        states.findByUserIdAndJobId(userId, jobId).filter(UserJobState::isDiscarded).ifPresent(s -> {
            s.setDiscarded(false);
            states.save(s);
        });
        personalization.evaluateForUser(userId, job);
        events.save(new ApplicationEvent(application.getId(), ApplicationEvent.Type.CREATED, null, status,
                "Criada a partir da vaga coletada"));
        audit.record("APPLICATION_CREATED", "Application", application.getId(), company + " — " + job.getTitle());
        return views(List.of(application)).get(0);
    }

    @Transactional
    public ApplicationView createManual(ManualApplicationRequest request) {
        JobApplication application = new JobApplication(null, request.companyName().trim(), request.jobTitle().trim(),
                blankToNull(request.applyUrl()));
        application.setUserId(accounts.current().getId());
        ApplicationStatus status = request.status() == null ? ApplicationStatus.SAVED : request.status();
        application.moveTo(status);
        application.setNotes(blankToNull(request.notes()));
        applications.save(application);
        events.save(new ApplicationEvent(application.getId(), ApplicationEvent.Type.CREATED, null, status,
                "Registrada manualmente"));
        audit.record("APPLICATION_CREATED", "Application", application.getId(),
                application.getCompanyName() + " — " + application.getJobTitle());
        return views(List.of(application)).get(0);
    }

    @Transactional
    public ApplicationView update(UUID id, ApplicationUpdate u) {
        JobApplication application = find(id);
        String previousFeedback = application.getFeedback();
        application.setSalaryExpectation(u.salaryExpectation());
        application.setNegotiatedSalary(u.negotiatedSalary());
        application.setRecruiterName(blankToNull(u.recruiterName()));
        application.setRecruiterContact(blankToNull(u.recruiterContact()));
        application.setNextStep(blankToNull(u.nextStep()));
        application.setNextStepAt(u.nextStepAt());
        if (u.appliedAt() != null) {
            application.setAppliedAt(u.appliedAt());
        }
        application.setNotes(blankToNull(u.notes()));
        application.setFeedback(blankToNull(u.feedback()));
        application.touch();
        applications.save(application);
        if (application.getFeedback() != null && !Objects.equals(previousFeedback, application.getFeedback())) {
            events.save(new ApplicationEvent(id, ApplicationEvent.Type.FEEDBACK, null, null, application.getFeedback()));
        }
        return views(List.of(application)).get(0);
    }

    @Transactional
    public ApplicationView move(UUID id, StatusChange change) {
        JobApplication application = find(id);
        ApplicationStatus from = application.getStatus();
        if (from == change.status()) {
            return views(List.of(application)).get(0);
        }
        application.moveTo(change.status());
        applications.save(application);
        events.save(new ApplicationEvent(id, ApplicationEvent.Type.STATUS_CHANGED, from, change.status(),
                blankToNull(change.note())));
        audit.record("APPLICATION_STATUS", "Application", id, from + " → " + change.status());
        return views(List.of(application)).get(0);
    }

    @Transactional
    public EventView addNote(UUID id, String text) {
        JobApplication application = find(id);
        application.touch();
        applications.save(application);
        return EventView.of(events.save(new ApplicationEvent(id, ApplicationEvent.Type.NOTE, null, null, text.trim())));
    }

    @Transactional(readOnly = true)
    public List<EventView> events(UUID id) {
        find(id);
        return events.findByApplicationIdOrderByOccurredAtDesc(id).stream().map(EventView::of).toList();
    }

    @Transactional
    public void delete(UUID id) {
        JobApplication application = find(id);
        events.deleteByApplicationId(id);
        applications.delete(application);
        audit.record("APPLICATION_DELETED", "Application", id,
                application.getCompanyName() + " — " + application.getJobTitle());
    }

    private JobApplication find(UUID id) {
        // Só as candidaturas do próprio usuário: a de outro usuário responde como inexistente (404)
        return applications.findByIdAndUserId(id, accounts.current().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidatura não encontrada: " + id));
    }

    /** Converte em views carregando as vagas vinculadas numa única consulta. */
    private List<ApplicationView> views(List<JobApplication> list) {
        List<UUID> jobIds = list.stream().map(JobApplication::getJobId).filter(Objects::nonNull).toList();
        Map<UUID, Job> linked = jobIds.isEmpty() ? Map.of()
                : jobs.findAllById(jobIds).stream().collect(Collectors.toMap(Job::getId, Function.identity()));
        UUID userId = list.isEmpty() || list.get(0).getUserId() == null ? accounts.current().getId() : list.get(0).getUserId();
        Map<UUID, Integer> scores = jobIds.isEmpty() ? Map.of()
                : matches.findByUserIdAndJobIdIn(userId, jobIds).stream()
                .collect(Collectors.toMap(UserJobMatch::getJobId, UserJobMatch::getScore));
        return list.stream().map(a -> {
            Job job = a.getJobId() == null ? null : linked.get(a.getJobId());
            return new ApplicationView(a.getId(), a.getJobId(), a.getCompanyName(), a.getJobTitle(), a.getApplyUrl(),
                    a.getStatus(), a.getStatus().label(), a.getAppliedAt(), a.getSalaryExpectation(),
                    a.getNegotiatedSalary(), a.getRecruiterName(), a.getRecruiterContact(), a.getNextStep(),
                    a.getNextStepAt(), a.getNotes(), a.getFeedback(),
                    job == null ? null : scores.get(job.getId()),
                    job == null ? null : job.getStatus().name(),
                    a.getCreatedAt(), a.getUpdatedAt());
        }).toList();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
