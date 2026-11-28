package com.nexoralabs.worksphere.task.service;

import com.nexoralabs.worksphere.shared.api.ApiResponse;
import com.nexoralabs.worksphere.shared.exception.ApiException;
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
public class ProjectServiceClient implements ProjectDirectory {
    private final RestClient client;

    public ProjectServiceClient(RestClient.Builder builder,
            @Value("${worksphere.services.project.url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    @Override
    public ProjectInfo getProject(UUID projectId, String authorizationHeader) {
        try {
            ApiResponse<ProjectResponse> response = client.get()
                    .uri("/api/v1/projects/{projectId}", projectId)
                    .headers(headers -> forwardAuthorization(headers, authorizationHeader))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() { });
            if (response == null || response.data() == null) {
                throw unavailable();
            }
            ProjectResponse project = response.data();
            return new ProjectInfo(project.id(), project.organizationId(), project.projectManagerId(),
                    project.status());
        } catch (RestClientResponseException exception) {
            throw downstreamFailure(exception, "Project service");
        } catch (RestClientException exception) {
            throw unavailable();
        }
    }

    private void forwardAuthorization(HttpHeaders headers, String authorizationHeader) {
        if (authorizationHeader != null && !authorizationHeader.isBlank()) {
            headers.set(HttpHeaders.AUTHORIZATION, authorizationHeader);
        }
    }

    private ApiException downstreamFailure(RestClientResponseException exception, String service) {
        HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
        if (status == HttpStatus.NOT_FOUND || status == HttpStatus.FORBIDDEN || status == HttpStatus.UNAUTHORIZED) {
            return new ApiException(status == HttpStatus.NOT_FOUND ? "NOT_FOUND" : status.name(),
                    service + " rejected the request", status);
        }
        return unavailable();
    }

    private ApiException unavailable() {
        return new ApiException("PROJECT_SERVICE_UNAVAILABLE", "Project information could not be verified",
                HttpStatus.SERVICE_UNAVAILABLE);
    }

    private record ProjectResponse(UUID id, UUID organizationId, UUID projectManagerId, String status) { }
}