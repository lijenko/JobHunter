package com.jobhunter.feedback.application;

import com.jobhunter.feedback.domain.UserFeedback;
import com.jobhunter.feedback.infrastructure.UserFeedbackRepository;
import com.jobhunter.job.domain.Job;
import com.jobhunter.job.infrastructure.JobRepository;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FeedbackLearningTest {

    private final UUID user = UUID.randomUUID();
    private final UUID supportCompany = UUID.randomUUID();
    private final UserFeedbackRepository feedback = mock(UserFeedbackRepository.class);
    private final JobRepository jobs = mock(JobRepository.class);
    private final FeedbackLearning learning = new FeedbackLearning(feedback, jobs);
    private final List<UserFeedback> labels = new ArrayList<>();
    private final List<Job> stored = new ArrayList<>();

    private Job job(String track, String type, UUID company) {
        Job job = new Job(company, UUID.randomUUID(), UUID.randomUUID().toString(), "Vaga " + track,
                "https://x", UUID.randomUUID().toString(), UUID.randomUUID().toString());
        job.setCareerTrack(track);
        job.setOpportunityType(type);
        stored.add(job);
        return job;
    }

    private void label(Job job, UserFeedback.Label label, UserFeedback.Reason reason) {
        UserFeedback f = new UserFeedback(user, job.getId());
        f.label(label, reason, null, job.getTitle(), "Empresa X", 70, 50, true, "2.2", 1);
        labels.add(f);
    }

    private FeedbackLearning.Adjustment adjust(Job job) {
        when(feedback.findByUserIdOrderByUpdatedAtDesc(user)).thenReturn(labels);
        when(jobs.findAllById(any())).thenReturn(stored);
        learning.invalidate(user);
        return learning.adjustmentFor(user, job);
    }

    @Test
    void umCliqueNaoMudaNadaPadraoRepetidoSim() {
        Job a = job("INFRASTRUCTURE", "OPERATIONAL", supportCompany);
        label(a, UserFeedback.Label.IRRELEVANT, UserFeedback.Reason.OPERATIONAL);
        Job nova = job("INFRASTRUCTURE", "OPERATIONAL", UUID.randomUUID());
        assertThat(adjust(nova).points()).isZero();

        Job b = job("INFRASTRUCTURE", "OPERATIONAL", UUID.randomUUID());
        label(b, UserFeedback.Label.IRRELEVANT, UserFeedback.Reason.OPERATIONAL);
        FeedbackLearning.Adjustment adj = adjust(nova);
        assertThat(adj.points()).isEqualTo(-12); // -6 área + -6 operacional
        assertThat(adj.notes()).anyMatch(n -> n.contains("operacionais/de suporte"));
    }

    @Test
    void vagaRotuladaNaoInfluenciaAPropriaNota() {
        Job a = job("DATA", null, UUID.randomUUID());
        Job b = job("DATA", null, UUID.randomUUID());
        label(a, UserFeedback.Label.IRRELEVANT, UserFeedback.Reason.CAREER);
        label(b, UserFeedback.Label.IRRELEVANT, UserFeedback.Reason.CAREER);
        assertThat(adjust(a).points()).isZero(); // sem o próprio rótulo, sobra 1 sinal
        assertThat(adjust(job("DATA", null, UUID.randomUUID())).points()).isEqualTo(-6);
    }

    @Test
    void motivoDecideOQueAprenderERelevantesCompensam() {
        // Rejeitar por local não pune a área nem a empresa
        Job a = job("BACKEND", "ENGINEERING", supportCompany);
        Job b = job("BACKEND", "ENGINEERING", supportCompany);
        label(a, UserFeedback.Label.IRRELEVANT, UserFeedback.Reason.LOCATION);
        label(b, UserFeedback.Label.IRRELEVANT, UserFeedback.Reason.LOCATION);
        assertThat(adjust(job("BACKEND", "ENGINEERING", supportCompany)).points()).isZero();

        // Rejeitar a empresa duas vezes pune só a empresa
        labels.clear();
        label(a, UserFeedback.Label.IRRELEVANT, UserFeedback.Reason.COMPANY);
        label(b, UserFeedback.Label.IRRELEVANT, UserFeedback.Reason.COMPANY);
        FeedbackLearning.Adjustment company = adjust(job("BACKEND", "ENGINEERING", supportCompany));
        assertThat(company.points()).isEqualTo(-6);
        assertThat(company.notes()).singleElement().asString().contains("empresa");

        // Duas aprovações de backend/engenharia dão bônus limitado
        labels.clear();
        label(a, UserFeedback.Label.RELEVANT, null);
        label(b, UserFeedback.Label.RELEVANT, null);
        assertThat(adjust(job("BACKEND", "ENGINEERING", UUID.randomUUID())).points()).isEqualTo(FeedbackLearning.TOTAL_MAX);
    }

    @Test
    void limitesPorCaracteristicaETotal() {
        assertThat(FeedbackLearning.points(0, 1)).isZero();
        assertThat(FeedbackLearning.points(1, 2)).isZero();
        assertThat(FeedbackLearning.points(0, 2)).isEqualTo(-6);
        assertThat(FeedbackLearning.points(0, 10)).isEqualTo(FeedbackLearning.FEATURE_MIN);
        assertThat(FeedbackLearning.points(10, 0)).isEqualTo(FeedbackLearning.FEATURE_MAX);
    }
}
