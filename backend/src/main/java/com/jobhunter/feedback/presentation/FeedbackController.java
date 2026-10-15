package com.jobhunter.feedback.presentation;

import com.jobhunter.feedback.application.FeedbackDtos.FeedbackView;
import com.jobhunter.feedback.application.FeedbackDtos.LabelRequest;
import com.jobhunter.feedback.application.FeedbackDtos.RankingQuality;
import com.jobhunter.feedback.application.FeedbackService;
import com.jobhunter.feedback.domain.UserFeedback;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Feedback do usuário (relevante/irrelevante + motivo) e qualidade do ranking sobre as vagas rotuladas.
 * Rotular não esconde nem altera a vaga: é medição.
 */
@RestController
@RequestMapping("/api/v1")
public class FeedbackController {

    private final FeedbackService service;

    public FeedbackController(FeedbackService service) {
        this.service = service;
    }

    @PutMapping("/jobs/{jobId}/feedback")
    public FeedbackView label(@PathVariable UUID jobId, @Valid @RequestBody LabelRequest request) {
        return service.label(jobId, request);
    }

    @DeleteMapping("/jobs/{jobId}/feedback")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable UUID jobId) {
        service.remove(jobId);
    }

    @GetMapping("/feedback")
    public List<FeedbackView> list() {
        return service.list();
    }

    /** Rótulos do usuário para vagas específicas: {@code ?jobIds=a,b,c}. */
    @GetMapping("/feedback/labels")
    public Map<UUID, UserFeedback.Label> labels(@RequestParam("jobIds") List<UUID> jobIds) {
        return service.labelsFor(jobIds.stream().limit(500).toList());
    }

    @GetMapping("/feedback/reasons")
    public List<Map<String, String>> reasons() {
        return Arrays.stream(UserFeedback.Reason.values())
                .map(r -> Map.of("value", r.name(), "label", r.label()))
                .toList();
    }

    /** Precision@5/@10/@20, acurácia par a par, falsos positivos/negativos e rejeições por motivo. */
    @GetMapping("/feedback/quality")
    public RankingQuality quality() {
        return service.quality();
    }

    /** O que o ranking aprendeu com os 👍/👎 (padrões repetidos) e quantos pontos cada um vale. */
    @GetMapping("/feedback/learned")
    public List<com.jobhunter.feedback.application.FeedbackLearning.LearnedFeature> learned() {
        return service.learnedFeatures();
    }
}
