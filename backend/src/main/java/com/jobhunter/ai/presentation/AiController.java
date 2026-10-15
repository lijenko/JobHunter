package com.jobhunter.ai.presentation;

import com.jobhunter.account.application.AccountService;
import com.jobhunter.account.domain.AppUser;
import com.jobhunter.ai.application.JobAiService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Estado da camada de IA. Uso de tokens e custo só para o dono da instância (quem paga a conta). */
@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    private final JobAiService jobAi;
    private final AccountService accounts;

    public AiController(JobAiService jobAi, AccountService accounts) {
        this.jobAi = jobAi;
        this.accounts = accounts;
    }

    @GetMapping("/status")
    public JobAiService.Status status() {
        JobAiService.Status status = jobAi.status();
        if (accounts.current().getRole() != AppUser.Role.OWNER) {
            return new JobAiService.Status(status.enabled(), status.model(), status.analyzedJobs(), status.pendingJobs(), null);
        }
        return status;
    }
}
