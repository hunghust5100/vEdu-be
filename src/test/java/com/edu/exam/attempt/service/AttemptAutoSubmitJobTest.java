package com.edu.exam.attempt.service;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AttemptAutoSubmitJobTest {

    @Mock private AttemptService attemptService;

    @InjectMocks private AttemptAutoSubmitJob job;

    @Test
    void autoSubmitExpired_delegatesWithConfiguredBatchSize() {
        ReflectionTestUtils.setField(job, "batchSize", 25);
        when(attemptService.autoSubmitExpiredAttempts(25)).thenReturn(3);

        job.autoSubmitExpired();

        verify(attemptService).autoSubmitExpiredAttempts(25);
    }
}
