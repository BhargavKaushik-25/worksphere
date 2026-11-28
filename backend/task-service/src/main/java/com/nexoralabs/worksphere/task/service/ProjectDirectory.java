package com.nexoralabs.worksphere.task.service;

import java.util.UUID;

public interface ProjectDirectory {
    ProjectInfo getProject(UUID projectId, String authorizationHeader);

    record ProjectInfo(UUID id, UUID organizationId, UUID projectManagerId, String status) { }
}