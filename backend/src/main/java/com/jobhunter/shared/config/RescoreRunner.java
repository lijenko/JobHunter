package com.jobhunter.shared.config;

import com.jobhunter.matching.application.JobEvaluationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * Recalcula o score de todas as vagas no startup, garantindo que mudanças nas
 * regras de matching (novos bônus/penalidades) se apliquem também às vagas já
 * coletadas. Não gera notificações retroativas.
 */
@Configuration
public class RescoreRunner {

    private static final Logger log = LoggerFactory.getLogger(RescoreRunner.class);

    @Bean
    @Order(4)
    CommandLineRunner rescoreJobs(JobEvaluationService evaluationService) {
        return args -> {
            int changed = evaluationService.reevaluateAll("startup");
            if (changed > 0) {
                log.info("Re-score: {} vagas tiveram score/trilha/urgência/arquivamento atualizados.", changed);
            }
        };
    }
}

