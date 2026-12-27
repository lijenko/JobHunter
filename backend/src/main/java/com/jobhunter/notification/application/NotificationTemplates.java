package com.jobhunter.notification.application;

import com.jobhunter.company.domain.Company;
import com.jobhunter.job.domain.Job;
import com.jobhunter.salary.application.SalaryEstimation;
import com.jobhunter.salary.application.SalaryEstimator;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
public class NotificationTemplates {
    private final SalaryEstimator salaries;

    public NotificationTemplates(SalaryEstimator salaries) {
        this.salaries = salaries;
    }

    public static String salaryLine(SalaryEstimation.Estimate estimate) {
        return "Salário não divulgado · " + estimate.shortLabel();
    }

    public String newJobMessage(Job job, Company company, int score, List<String> matchReasons) {
        return buildMessage("🚀 Nova vaga encontrada!\n\n", job, company, score, matchReasons);
    }

    public String urgentJobMessage(Job job, Company company, int score, List<String> matchReasons) {
        return buildMessage("🚨🚨 URGÊNCIA 🚨🚨\n"
                + "Vaga da busca prioritária (empresa-alvo + cargo de entrada) — candidate-se o quanto antes!\n\n",
                job, company, score, matchReasons);
    }

    private String buildMessage(String header, Job job, Company company, int score, List<String> matchReasons) {
        StringBuilder sb = new StringBuilder();
        sb.append(header);
        sb.append("🏢 Empresa: ").append(company != null ? company.getName() : "—").append("\n");
        sb.append("💼 Cargo: ").append(job.getTitle()).append("\n");
        sb.append("📊 Match: ").append(score).append("/100\n");
        if (job.getSeniority() != null) {
            sb.append("🎯 Nível: ").append(job.getSeniority()).append("\n");
        }
        if (job.getLocation() != null && !job.getLocation().isBlank()) {
            sb.append("📍 Local: ").append(job.getLocation()).append("\n");
        }
        if (job.getPublishedAt() != null) {
            var formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
                    .withZone(ZoneId.of("America/Sao_Paulo"));
            sb.append("🗓 Publicada em: ").append(formatter.format(job.getPublishedAt())).append("\n");
        }
        if (job.getWorkMode() != null) {
            sb.append("🏠 Modalidade: ").append(job.getWorkMode()).append("\n");
        }
        if (job.getSalaryInfo() != null && !job.getSalaryInfo().isBlank()) {
            sb.append("💰 Salário: ").append(job.getSalaryInfo()).append("\n");
        }
        if (job.getSalaryMin() == null) {
            sb.append("💰 ").append(salaryLine(salaries.estimate(job))).append("\n");
        }
        if (job.getContractInfo() != null && !job.getContractInfo().isBlank()) {
            sb.append("📆 Contrato: ").append(job.getContractInfo()).append("\n");
        }
        if (job.getBenefits() != null && !job.getBenefits().isBlank()) {
            sb.append("🎁 Benefícios: ").append(job.getBenefits()).append("\n");
        }
        if (matchReasons != null && !matchReasons.isEmpty()) {
            sb.append("\n✅ Principais matches:\n");
            matchReasons.stream().limit(6).forEach(r -> sb.append("• ").append(r).append("\n"));
        }
        sb.append("\n🔗 Candidatar-se: ").append(job.getApplyUrl());
        return sb.toString();
    }
}

