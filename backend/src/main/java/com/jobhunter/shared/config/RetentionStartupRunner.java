package com.jobhunter.shared.config;

import com.jobhunter.job.application.JobRetentionService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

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
