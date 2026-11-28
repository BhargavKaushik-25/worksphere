package com.nexoralabs.worksphere.task.service;

import java.util.UUID;

public interface EmployeeDirectory {
    EmployeeInfo getEmployee(UUID employeeId, UUID organizationId, String authorizationHeader);
    EmployeeInfo getCurrentEmployee(String authorizationHeader);

    record EmployeeInfo(UUID id, UUID organizationId, UUID authUserId, String status) { }
}