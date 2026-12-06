package com.jobhunter.shared.config;

import com.jobhunter.company.application.CompanyClassifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * Aplica o catálogo de empresas-alvo (company-classification.csv) a todas as empresas no startup,
 * ANTES do re-score (RescoreRunner, ordem 4) — assim a nova prioridade já entra no score de todas as vagas.
 */
@Configuration
public class CompanyClassificationRunner {

    private static final Logger log = LoggerFactory.getLogger(CompanyClassificationRunner.class);

    @Bean
    @Order(3)
    CommandLineRunner classifyCompanies(CompanyClassifier classifier) {
        return args -> {
            int changed = classifier.applyToAll();
            log.info("Classificação de empresas: {} entrada(s) no catálogo, {} empresa(s) atualizada(s).",
                    classifier.entries().size(), changed);
        };
    }
}

