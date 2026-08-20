package com.skala.helpdesk.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "audit_events", indexes = {
        @Index(name = "idx_audit_created", columnList = "createdAt"),
        @Index(name = "idx_audit_conversation", columnList = "conversationId")
})
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private String eventType;
    @Column(nullable = false)
    private String userId;
    private String conversationId;
    private String operation;
    private boolean success;
    private long durationMs;
    @Column(length = 1000)
    private String detail;

    protected AuditEvent() {}

    public AuditEvent(String eventType, String userId, String conversationId, String operation,
                      boolean success, long durationMs, String detail) {
        this.createdAt = Instant.now();
        this.eventType = eventType;
        this.userId = userId;
        this.conversationId = conversationId;
        this.operation = operation;
        this.success = success;
        this.durationMs = durationMs;
        this.detail = detail;
    }

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public String getEventType() { return eventType; }
    public String getUserId() { return userId; }
    public String getConversationId() { return conversationId; }
    public String getOperation() { return operation; }
    public boolean isSuccess() { return success; }
    public long getDurationMs() { return durationMs; }
    public String getDetail() { return detail; }
}
