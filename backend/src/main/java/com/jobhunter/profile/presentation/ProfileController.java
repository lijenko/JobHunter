package com.jobhunter.profile.presentation;

import com.jobhunter.profile.application.CandidateProfileService;
import com.jobhunter.profile.application.ProfileDtos.BulkSkillRequest;
import com.jobhunter.profile.application.ProfileDtos.ExperienceRequest;
import com.jobhunter.profile.application.ProfileDtos.ProfileUpdate;
import com.jobhunter.profile.application.ProfileDtos.ProfileView;
import com.jobhunter.profile.application.ProfileDtos.ResumeImportResult;
import com.jobhunter.profile.application.ProfileDtos.SkillRequest;
import com.jobhunter.profile.application.ResumeImportService;
import com.jobhunter.profile.domain.DataOrigin;
import com.jobhunter.profile.domain.Resume;
import com.jobhunter.profile.domain.Skill;
import com.jobhunter.profile.domain.WorkExperience;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Perfil do candidato: dados gerais, skills, experiências e currículos. Toda alteração relevante
 * incrementa a versão do perfil e dispara a reavaliação das vagas em segundo plano.
 */
@RestController
@RequestMapping("/api/v1/profile")
public class ProfileController {

    private final CandidateProfileService profileService;
    private final ResumeImportService resumeService;
    private final com.jobhunter.personalization.application.PersonalizationService personalization;
    private final com.jobhunter.account.application.AccountService accounts;
    private final com.jobhunter.ai.application.ResumeInsightReader resumeAi;

    public ProfileController(CandidateProfileService profileService, ResumeImportService resumeService,
                             com.jobhunter.personalization.application.PersonalizationService personalization,
                             com.jobhunter.account.application.AccountService accounts,
                             com.jobhunter.ai.application.ResumeInsightReader resumeAi) {
        this.profileService = profileService;
        this.resumeService = resumeService;
        this.personalization = personalization;
        this.accounts = accounts;
        this.resumeAi = resumeAi;
    }

    @GetMapping
    public ProfileView get() {
        return profileService.view();
    }

    @PutMapping
    public ProfileView update(@Valid @RequestBody ProfileUpdate update) {
        return profileService.update(update);
    }

    // ── Skills ──

    @PostMapping("/skills")
    @ResponseStatus(HttpStatus.CREATED)
    public Skill addSkill(@Valid @RequestBody SkillRequest request) {
        return profileService.addSkill(request, DataOrigin.MANUAL);
    }

    /** Adiciona várias skills de uma vez (ex.: as confirmadas após importar um currículo). */
    @PostMapping("/skills/bulk")
    public List<Skill> addSkills(@Valid @RequestBody BulkSkillRequest request) {
        return profileService.addSkills(request);
    }

    @PutMapping("/skills/{id}")
    public Skill updateSkill(@PathVariable UUID id, @Valid @RequestBody SkillRequest request) {
        return profileService.updateSkill(id, request);
    }

    @DeleteMapping("/skills/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSkill(@PathVariable UUID id) {
        profileService.deleteSkill(id);
    }

    // ── Experiências ──

    @PostMapping("/experiences")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkExperience addExperience(@Valid @RequestBody ExperienceRequest request) {
        return profileService.saveExperience(null, request);
    }

    @PutMapping("/experiences/{id}")
    public WorkExperience updateExperience(@PathVariable UUID id, @Valid @RequestBody ExperienceRequest request) {
        return profileService.saveExperience(id, request);
    }

    @DeleteMapping("/experiences/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteExperience(@PathVariable UUID id) {
        profileService.deleteExperience(id);
    }

    // ── Currículos ──

    /**
     * Importa PDF, DOCX ou TXT (até 10 MB). Retorna o texto extraído e as tecnologias detectadas,
     * com o trecho de evidência; nada entra no perfil sem confirmação (use /skills/bulk).
     */
    @PostMapping(value = "/resumes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeImportResult importResume(@RequestParam("file") MultipartFile file) {
        try {
            return resumeService.importResume(file);
        } catch (IOException e) {
            throw new IllegalArgumentException("Não foi possível ler o arquivo: " + e.getMessage());
        }
    }

    @GetMapping("/resumes/{id}")
    public ResumeText getResume(@PathVariable UUID id) {
        Resume resume = resumeService.get(id);
        return new ResumeText(resume.getId(), resume.getFileName(), resume.getUploadedAt(), resume.getExtractedText());
    }

    /**
     * Lê o currículo com a IA e devolve sugestões com evidência (competências, experiências, título, idiomas).
     * Nada é gravado: o usuário escolhe o que entra no perfil.
     */
    @PostMapping("/resumes/{id}/ai-suggestions")
    public com.jobhunter.ai.application.ResumeInsightReader.Suggestions resumeSuggestions(@PathVariable UUID id) {
        return resumeAi.suggest(id);
    }

    @DeleteMapping("/resumes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteResume(@PathVariable UUID id) {
        resumeService.delete(id);
    }

    /** Reavalia todas as vagas para o usuário (normalmente automático após mudanças no perfil). */
    @PostMapping("/reevaluate")
    public Map<String, Object> reevaluate() {
        int changed = personalization.recomputeUser(accounts.current().getId());
        return Map.of("updatedJobs", changed);
    }

    public record ResumeText(UUID id, String fileName, Instant uploadedAt, String text) {
    }
}
