package com.jobhunter.feedback.application;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FeedbackServiceTest {
    @Test
    void acuraciaParAPar() {
        assertThat(FeedbackService.pairwise(new int[]{90, 80}, new int[]{40, 30})).isEqualTo(1.0);
        assertThat(FeedbackService.pairwise(new int[]{20}, new int[]{40, 30})).isEqualTo(0.0);
        assertThat(FeedbackService.pairwise(new int[]{50}, new int[]{50})).isEqualTo(0.5);
        assertThat(FeedbackService.pairwise(new int[]{70, 30}, new int[]{50})).isEqualTo(0.5);
        assertThat(FeedbackService.pairwise(new int[]{}, new int[]{50})).isNull();
    }
}
