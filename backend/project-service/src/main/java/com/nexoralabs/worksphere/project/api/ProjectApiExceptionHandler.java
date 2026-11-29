package com.nexoralabs.worksphere.project.api;

import com.nexoralabs.worksphere.shared.api.ApiErrorResponse;
import com.nexoralabs.worksphere.shared.exception.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ProjectApiExceptionHandler {
    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiErrorResponse> handleApiException(ApiException exception, HttpServletRequest request) {
        int status = exception.getStatus().value();
        ApiErrorResponse response = new ApiErrorResponse(false, exception.getErrorCode(), exception.getMessage(),
                Instant.now(), status, request.getRequestURI(), List.of());
        return ResponseEntity.status(status).body(response);
    }
}