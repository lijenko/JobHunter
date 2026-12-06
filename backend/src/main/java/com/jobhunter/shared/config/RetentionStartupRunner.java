package com.jobhunter.shared.config;

import com.jobhunter.job.application.JobRetentionService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * Aplica a política de retenção no startup, logo após o re-score (Order 4), para que a
 * limpeza use os scores já atualizados e não concorra com o re-score.
 */
@Configuration
public class RetentionStartupRunner {

    @Bean
    @Order(5)
    CommandLineRunner purgeOnStartup(JobRetentionService retentionService) {
        return args -> {
            if (retentionService.enabled()) {
                retentionService.purge();
            }
        };
    }
}
