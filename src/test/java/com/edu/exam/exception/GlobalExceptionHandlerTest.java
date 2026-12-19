package com.edu.exam.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.edu.exam.common.response.ApiResponse;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleOptimisticLockingFailure_returns409ConflictForSpringException() {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/v1/questions/123");
        ObjectOptimisticLockingFailureException ex = new ObjectOptimisticLockingFailureException("Question", "123");

        ResponseEntity<ApiResponse<Void>> response = handler.handleOptimisticLockingFailure(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().isSuccess()).isFalse();
        assertThat(response.getBody().getCode()).isEqualTo(ErrorCode.CONFLICT.getCode());
        assertThat(response.getBody().getPath()).isEqualTo("/api/v1/questions/123");
    }

    @Test
    void handleOptimisticLockingFailure_returns409ConflictForJpaException() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/questions/123/comments");
        OptimisticLockException ex = new OptimisticLockException("Row was updated or deleted");

        ResponseEntity<ApiResponse<Void>> response = handler.handleOptimisticLockingFailure(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo(ErrorCode.CONFLICT.getCode());
    }
}
