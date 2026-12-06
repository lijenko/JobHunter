package com.jobhunter.feedback.application;

import com.jobhunter.personalization.application.PersonalizationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Depois de 👍/👎, reavalia as vagas do usuário com o que foi aprendido — agrupando vários cliques seguidos
 * num só recálculo, em segundo plano.
 */
@Component
public class FeedbackRecompute {

    private static final Logger log = LoggerFactory.getLogger(FeedbackRecompute.class);

    private final Set<UUID> pending = ConcurrentHashMap.newKeySet();
    private final PersonalizationService personalization;

    public FeedbackRecompute(PersonalizationService personalization) {
        this.personalization = personalization;
    }

    public void markChanged(UUID userId) {
        pending.add(userId);
    }

    @Scheduled(fixedDelayString = "${job-hunter.feedback.recompute-delay-ms:15000}",
            initialDelayString = "${job-hunter.feedback.recompute-delay-ms:15000}")
    public void run() {
        for (UUID userId : new ArrayList<>(pending)) {
            pending.remove(userId);
            try {
                int changed = personalization.recomputeUser(userId);
                log.info("Feedback aplicado ao ranking do usuário {}: {} avaliação(ões) alterada(s)", userId, changed);
            } catch (RuntimeException e) {
                log.warn("Falha ao reavaliar o usuário {} após feedback: {}", userId, e.getMessage());
            }
        }
    }
}
