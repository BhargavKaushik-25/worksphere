package com.nexoralabs.worksphere.task.repository;

import com.nexoralabs.worksphere.task.domain.TaskHistory;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskHistoryRepository extends JpaRepository<TaskHistory, UUID> {
    List<TaskHistory> findByTaskIdAndDeletedFalseOrderByCreatedAtDesc(UUID taskId);
}