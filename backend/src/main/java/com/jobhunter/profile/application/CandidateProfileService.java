package com.jobhunter.profile.application;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.matching.application.MatchProfile;
import com.jobhunter.matching.application.MatchProfileProperties;
import com.jobhunter.matching.application.MatchProfileProvider;
import com.jobhunter.matching.application.TechCatalog;
import com.jobhunter.profile.application.ProfileDtos.BulkSkillRequest;
import com.jobhunter.profile.application.ProfileDtos.ExperienceRequest;
import com.jobhunter.profile.application.ProfileDtos.ProfileUpdate;
import com.jobhunter.profile.application.ProfileDtos.ProfileView;
import com.jobhunter.profile.application.ProfileDtos.ResumeView;
import com.jobhunter.profile.application.ProfileDtos.SkillRequest;
import com.jobhunter.profile.domain.CandidateProfile;
import com.jobhunter.profile.domain.DataOrigin;
import com.jobhunter.profile.domain.Skill;
import com.jobhunter.profile.domain.SkillProficiency;
import com.jobhunter.profile.domain.WorkExperience;
import com.jobhunter.profile.infrastructure.CandidateProfileRepository;
import com.jobhunter.profile.infrastructure.ResumeRepository;
import com.jobhunter.profile.infrastructure.SkillRepository;
import com.jobhunter.profile.infrastructure.WorkExperienceRepository;
import com.jobhunter.shared.audit.AuditService;
import com.jobhunter.shared.exception.ResourceNotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Perfil do candidato, um por usuário. Fonte de verdade do matching: skills, cargos-alvo, localizações e
 * pretensão salarial. Mudanças relevantes incrementam a versão do perfil e publicam
 * {@link ProfileChangedEvent}, que dispara a reavaliação das vagas DAQUELE usuário.
 *
 * <p>Os valores do application.yml (job-hunter.profile) só servem de perfil inicial do dono; usuários novos
 * começam vazios e preenchem o próprio perfil.</p>
 */
@Service
public class CandidateProfileService implements MatchProfileProvider {

    private final CandidateProfileRepository profiles;
    private final SkillRepository skills;
    private final WorkExperienceRepository experiences;
    private final ResumeRepository resumes;
    private final MatchProfileProperties defaults;
    private final ApplicationEventPublisher events;
    private final AuditService audit;
    private final AccountService accounts;

    private final Map<UUID, MatchProfile> cache = new ConcurrentHashMap<>();

    public CandidateProfileService(CandidateProfileRepository profiles, SkillRepository skills,
                                   WorkExperienceRepository experiences, ResumeRepository resumes,
                                   MatchProfileProperties defaults, ApplicationEventPublisher events,
                                   AuditService audit, AccountService accounts) {
        this.profiles = profiles;
        this.skills = skills;
        this.experiences = experiences;
        this.resumes = resumes;
        this.defaults = defaults;
        this.events = events;
        this.audit = audit;
        this.accounts = accounts;
    }

    @Override
    public MatchProfile current() {
        return forUser(accounts.current().getId());
    }

    @Override
    public MatchProfile forUser(UUID userId) {
        return cache.computeIfAbsent(userId, this::build);
    }

    public void invalidate() {
        cache.clear();
    }

    @Override
    public void invalidate(UUID userId) {
        cache.remove(userId);
    }

    private MatchProfile build(UUID userId) {
        boolean owner = userId.equals(accounts.owner().getId());
        var stored = profiles.findFirstByUserIdOrderByCreatedAtAsc(userId);
        if (stored.isEmpty()) {
            return owner ? MatchProfile.fromProperties(defaults) : emptyProfile();
        }
        CandidateProfile p = stored.get();
        List<Skill> skillList = skills.findByProfileIdOrderByNameAsc(p.getId());
        List<MatchProfile.ProfileSkill> profileSkills = skillList.isEmpty() && owner
                ? MatchProfile.fromProperties(defaults).skills()
                : skillList.stream().map(s -> new MatchProfile.ProfileSkill(
                        s.getName(), s.getProficiency().weight(), s.getProficiency().name())).toList();
        return new MatchProfile(
                p.getVersion(),
                profileSkills,
                p.getTargetRoles().isEmpty() && owner ? defaults.desiredRoles() : p.getTargetRoles(),
                p.getPreferredLocations().isEmpty() && owner ? defaults.desiredLocations() : p.getPreferredLocations(),
                defaults.negativeKeywords(),
                defaults.nonTechKeywords(),
                p.getMinSalary(),
                p.isAcceptInternational(),
                p.getLanguages());
    }

    /** Usuário sem perfil: nenhuma skill nem cargo presumidos (nada de "experiência" que ele não declarou). */
    private MatchProfile emptyProfile() {
        return new MatchProfile(0, List.of(), List.of(), List.of(), defaults.negativeKeywords(),
                defaults.nonTechKeywords(), null, false, null);
    }

    @Transactional
    public CandidateProfile getOrCreate() {
        return getOrCreate(accounts.current().getId());
    }

    @Transactional
    public CandidateProfile getOrCreate(UUID userId) {
        return profiles.findFirstByUserIdOrderByCreatedAtAsc(userId).orElseGet(() -> {
            CandidateProfile created = new CandidateProfile(null);
            created.setUserId(userId);
            return profiles.save(created);
        });
    }

    @Transactional
    public ProfileView view() {
        CandidateProfile p = getOrCreate();
        List<ResumeView> resumeViews = resumes.findByProfileIdOrderByUploadedAtDesc(p.getId()).stream()
                .map(r -> new ResumeView(r.getId(), r.getFileName(), r.getContentType(), r.getSizeBytes(),
                        r.getExtractedText() == null ? 0 : r.getExtractedText().length(), r.getUploadedAt()))
                .toList();
        return new ProfileView(p.getId(), p.getFullName(), p.getHeadline(), p.getSummary(), p.getCareerGoal(),
                p.getTargetRoles(), p.getPreferredLocations(), p.getAcceptedWorkModes(), p.getMinSalary(),
                p.isAcceptInternational(), p.getLanguages(), p.getVersion(), p.getUpdatedAt(),
                skills.findByProfileIdOrderByNameAsc(p.getId()),
                experiences.findByProfileIdOrderByStartDateDesc(p.getId()),
                resumeViews);
    }

    @Transactional
    public ProfileView update(ProfileUpdate u) {
        CandidateProfile p = getOrCreate();
        p.setFullName(blankToNull(u.fullName()));
        p.setHeadline(blankToNull(u.headline()));
        p.setSummary(blankToNull(u.summary()));
        p.setCareerGoal(blankToNull(u.careerGoal()));
        if (u.targetRoles() != null) p.setTargetRoles(u.targetRoles());
        if (u.preferredLocations() != null) p.setPreferredLocations(u.preferredLocations());
        p.setAcceptedWorkModes(blankToNull(u.acceptedWorkModes()));
        p.setMinSalary(u.minSalary());
        if (u.acceptInternational() != null) p.setAcceptInternational(u.acceptInternational());
        p.setLanguages(blankToNull(u.languages()));
        changed(p, "PROFILE_UPDATED", "Perfil atualizado");
        return view();
    }

    @Transactional
    public Skill addSkill(SkillRequest req, DataOrigin origin) {
        CandidateProfile p = getOrCreate();
        Skill existing = findSameSkill(p.getId(), req.name());
        Skill skill = existing != null ? existing
                : new Skill(p.getId(), req.name(), proficiencyOrDefault(req.proficiency()), origin);
        skill.setProficiency(proficiencyOrDefault(req.proficiency()));
        skill.setYearsExperience(req.yearsExperience());
        skill.setEvidence(req.evidence());
        skills.save(skill);
        changed(p, "SKILL_SAVED", skill.getName() + " (" + skill.getProficiency() + ")");
        return skill;
    }

    @Transactional
    public List<Skill> addSkills(BulkSkillRequest req) {
        CandidateProfile p = getOrCreate();
        DataOrigin origin = req.source() == null ? DataOrigin.MANUAL : req.source();
        SkillProficiency proficiency = proficiencyOrDefault(req.proficiency());
        Set<String> seen = new HashSet<>();
        for (String name : req.names()) {
            String key = skillKey(name);
            if (!seen.add(key) || findSameSkill(p.getId(), name) != null) continue;
            skills.save(new Skill(p.getId(), name, proficiency, origin));
        }
        changed(p, "SKILLS_IMPORTED", String.join(", ", req.names()));
        return skills.findByProfileIdOrderByNameAsc(p.getId());
    }

    @Transactional
    public Skill updateSkill(UUID id, SkillRequest req) {
        CandidateProfile p = getOrCreate();
        Skill skill = skills.findById(id).filter(s -> s.getProfileId().equals(p.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Skill não encontrada: " + id));
        skill.setName(req.name());
        skill.setProficiency(proficiencyOrDefault(req.proficiency()));
        skill.setYearsExperience(req.yearsExperience());
        skill.setEvidence(req.evidence());
        skills.save(skill);
        changed(p, "SKILL_SAVED", skill.getName() + " (" + skill.getProficiency() + ")");
        return skill;
    }

    @Transactional
    public void deleteSkill(UUID id) {
        CandidateProfile p = getOrCreate();
        Skill skill = skills.findById(id).filter(s -> s.getProfileId().equals(p.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Skill não encontrada: " + id));
        skills.delete(skill);
        changed(p, "SKILL_DELETED", skill.getName());
    }

    @Transactional
    public WorkExperience saveExperience(UUID id, ExperienceRequest req) {
        CandidateProfile p = getOrCreate();
        WorkExperience exp = id == null
                ? new WorkExperience(p.getId(), req.company(), req.title(), DataOrigin.MANUAL)
                : experiences.findById(id).filter(e -> e.getProfileId().equals(p.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Experiência não encontrada: " + id));
        exp.setCompany(req.company());
        exp.setTitle(req.title());
        exp.setStartDate(req.startDate());
        exp.setEndDate(req.currentJob() ? null : req.endDate());
        exp.setCurrentJob(req.currentJob());
        exp.setDescription(blankToNull(req.description()));
        if (exp.getStartDate() != null && exp.getEndDate() != null && exp.getEndDate().isBefore(exp.getStartDate())) {
            throw new IllegalArgumentException("A data de término não pode ser anterior à de início");
        }
        audit.record("EXPERIENCE_SAVED", "WorkExperience", exp.getId(), exp.getTitle() + " @ " + exp.getCompany());
        return experiences.save(exp);
    }

    @Transactional
    public void deleteExperience(UUID id) {
        CandidateProfile p = getOrCreate();
        WorkExperience exp = experiences.findById(id).filter(e -> e.getProfileId().equals(p.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Experiência não encontrada: " + id));
        experiences.delete(exp);
        audit.record("EXPERIENCE_DELETED", "WorkExperience", id, exp.getTitle());
    }

    /** Nomes canônicos das skills atuais do usuário (para marcar o que o currículo traz de novo). */
    @Transactional(readOnly = true)
    public Set<String> skillKeys() {
        Set<String> keys = new HashSet<>();
        profiles.findFirstByUserIdOrderByCreatedAtAsc(accounts.current().getId()).ifPresent(p ->
                skills.findByProfileIdOrderByNameAsc(p.getId()).forEach(s -> keys.add(skillKey(s.getName()))));
        return keys;
    }

    public static String skillKey(String name) {
        return TechCatalog.canonicalize(name).orElse(name.trim()).toLowerCase(Locale.ROOT);
    }

    private Skill findSameSkill(UUID profileId, String name) {
        String key = skillKey(name);
        return skills.findByProfileIdOrderByNameAsc(profileId).stream()
                .filter(s -> skillKey(s.getName()).equals(key))
                .findFirst().orElse(null);
    }

    private void changed(CandidateProfile p, String action, String details) {
        p.bumpVersion();
        profiles.save(p);
        if (p.getUserId() != null) {
            cache.remove(p.getUserId());
        } else {
            cache.clear();
        }
        audit.record(action, "CandidateProfile", p.getId(), details);
        events.publishEvent(new ProfileChangedEvent(p.getUserId(), p.getVersion(), action));
    }

    private static SkillProficiency proficiencyOrDefault(SkillProficiency proficiency) {
        return proficiency == null ? SkillProficiency.EXPERIENCED : proficiency;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
