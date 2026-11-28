package com.nexoralabs.worksphere.task.repository;

import com.nexoralabs.worksphere.task.domain.Task;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TaskRepository extends JpaRepository<Task, UUID> {
    Optional<Task> findByIdAndDeletedFalse(UUID id);

    @Query("select t from Task t where t.organizationId = :organizationId and t.deleted = false "
            + "and (:projectId is null or t.projectId = :projectId) "
            + "and (:assigneeId is null or t.assigneeId = :assigneeId) "
            + "and (:priority is null or t.priority = :priority) "
            + "and (:status is null or t.status = :status) "
            + "and (:search = '' or lower(t.title) like lower(concat('%', :search, '%')) "
            + "or lower(coalesce(t.description, '')) like lower(concat('%', :search, '%'))) "
            + "order by t.createdAt desc")
    Page<Task> search(@Param("organizationId") UUID organizationId,
            @Param("projectId") UUID projectId, @Param("assigneeId") UUID assigneeId,
            @Param("priority") Task.Priority priority, @Param("status") Task.Status status,
            @Param("search") String search, Pageable pageable);
}