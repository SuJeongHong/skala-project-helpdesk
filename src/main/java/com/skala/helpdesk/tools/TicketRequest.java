package com.skala.helpdesk.tools;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "ticket_requests", indexes = @Index(name = "idx_ticket_owner", columnList = "userId"))
public class TicketRequest {

    @Id
    private String id;

    @Column(nullable = false)
    private String orderId;
    @Column(nullable = false)
    private String userId;
    @Column(nullable = false)
    private String type;
    @Column(nullable = false, length = 1000)
    private String reason;
    @Column(nullable = false)
    private String status;
    @Column(nullable = false)
    private Instant createdAt;
    private Instant approvedAt;
    private String approver;

    protected TicketRequest() {}

    public TicketRequest(String id, String orderId, String userId, String type, String reason) {
        this.id = id;
        this.orderId = orderId;
        this.userId = userId;
        this.type = type;
        this.reason = reason;
        this.status = TicketStatus.PENDING_APPROVAL.name();
        this.createdAt = Instant.now();
    }

    public void approve(String approver) {
        if (!TicketStatus.PENDING_APPROVAL.name().equals(status)) {
            throw new IllegalStateException("승인 대기 중인 티켓만 승인할 수 있습니다.");
        }
        this.status = TicketStatus.OPEN.name();
        this.approver = approver;
        this.approvedAt = Instant.now();
    }

    public void reject(String approver) {
        if (!TicketStatus.PENDING_APPROVAL.name().equals(status)) {
            throw new IllegalStateException("승인 대기 중인 티켓만 거절할 수 있습니다.");
        }
        this.status = TicketStatus.REJECTED.name();
        this.approver = approver;
        this.approvedAt = Instant.now();
    }

    public String getId() { return id; }
    public String getOrderId() { return orderId; }
    public String getUserId() { return userId; }
    public String getType() { return type; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getApprovedAt() { return approvedAt; }
    public String getApprover() { return approver; }

    public enum TicketStatus { PENDING_APPROVAL, OPEN, REJECTED, CLOSED }
}
