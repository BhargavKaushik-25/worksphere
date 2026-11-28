package com.nexoralabs.worksphere.task.service;

import com.nexoralabs.worksphere.shared.api.ApiResponse;
import com.nexoralabs.worksphere.shared.exception.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class UserServiceClient implements EmployeeDirectory {
    private final RestClient client;

    public UserServiceClient(RestClient.Builder builder,
            @Value("${worksphere.services.user.url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    @Override
    public EmployeeInfo getEmployee(UUID employeeId, UUID organizationId, String authorizationHeader) {
        try {
            return get("/api/v1/employees/{employeeId}", employeeId, authorizationHeader);
        } catch (ApiException exception) {
            if (!"FORBIDDEN".equals(exception.getErrorCode())) {
                throw exception;
            }
        }
        try {
            ApiResponse<List<EmployeeResponse>> response = client.get()
                    .uri(uriBuilder -> uriBuilder.path("/api/v1/organizations/{organizationId}/employees")
                            .queryParam("search", "").build(organizationId))
                    .headers(headers -> forwardAuthorization(headers, authorizationHeader))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
            if (response == null || response.data() == null) {
                throw unavailable();
            }
            return response.data().stream()
                    .filter(employee -> employeeId.equals(employee.id()))
                    .findFirst()
                    .map(this::employeeInfo)
                    .orElseThrow(() -> new ApiException("NOT_FOUND", "Employee not found", HttpStatus.NOT_FOUND));
        } catch (RestClientResponseException exception) {
            throw downstreamFailure(exception);
        } catch (RestClientException exception) {
            throw unavailable();
        }
    }

    @Override
    public EmployeeInfo getCurrentEmployee(String authorizationHeader) {
        return get("/api/v1/employees/me", null, authorizationHeader);
    }

    private EmployeeInfo get(String path, UUID employeeId, String authorizationHeader) {
        try {
            RestClient.RequestHeadersSpec<?> request = employeeId == null
                    ? client.get().uri(path)
                    : client.get().uri(path, employeeId);
            ApiResponse<EmployeeResponse> response = request
                    .headers(headers -> forwardAuthorization(headers, authorizationHeader))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
            if (response == null || response.data() == null) {
                throw unavailable();
            }
            return employeeInfo(response.data());
        } catch (RestClientResponseException exception) {
            throw downstreamFailure(exception);
        } catch (RestClientException exception) {
            throw unavailable();
        }
    }

    private EmployeeInfo employeeInfo(EmployeeResponse employee) {
        return new EmployeeInfo(employee.id(), employee.organizationId(), employee.authUserId(), employee.status());
    }

    private void forwardAuthorization(HttpHeaders headers, String authorizationHeader) {
        if (authorizationHeader != null && !authorizationHeader.isBlank()) {
            headers.set(HttpHeaders.AUTHORIZATION, authorizationHeader);
        }
    }

    private ApiException downstreamFailure(RestClientResponseException exception) {
        HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
        if (status == HttpStatus.NOT_FOUND || status == HttpStatus.FORBIDDEN || status == HttpStatus.UNAUTHORIZED) {
            return new ApiException(status == HttpStatus.NOT_FOUND ? "NOT_FOUND" : status.name(),
                    "User service rejected the request", status);
        }
        return unavailable();
    }

    private ApiException unavailable() {
        return new ApiException("USER_SERVICE_UNAVAILABLE", "Employee information could not be verified",
                HttpStatus.SERVICE_UNAVAILABLE);
    }

    private record EmployeeResponse(UUID id, UUID organizationId, UUID authUserId, String status) { }
}