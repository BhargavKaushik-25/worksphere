package com.nexoralabs.worksphere.task.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "task_history")
public class TaskHistory {
    public enum Action { CREATED, UPDATED, ASSIGNED, STATUS_CHANGED, PRIORITY_CHANGED, COMPLETED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false)
    private Task task;
    @Column(name = "changed_by", nullable = false)
    private UUID changedBy;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private Action action;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "old_value", columnDefinition = "jsonb")
    private Map<String, Object> oldValue;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "new_value", columnDefinition = "jsonb")
    private Map<String, Object> newValue;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "created_by")
    private UUID createdBy;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Column(name = "updated_by")
    private UUID updatedBy;
    @Column(name = "deleted_at")
    private Instant deletedAt;
    @Column(name = "deleted_by")
    private UUID deletedBy;
    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;
    @Version
    private long version;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    public UUID getId() { return id; }
    public Task getTask() { return task; }
    public void setTask(Task value) { task = value; }
    public UUID getChangedBy() { return changedBy; }
    public void setChangedBy(UUID value) { changedBy = value; }
    public Action getAction() { return action; }
    public void setAction(Action value) { action = value; }
    public Map<String, Object> getOldValue() { return oldValue; }
    public void setOldValue(Map<String, Object> value) { oldValue = value; }
    public Map<String, Object> getNewValue() { return newValue; }
    public void setNewValue(Map<String, Object> value) { newValue = value; }
    public Instant getCreatedAt() { return createdAt; }
}