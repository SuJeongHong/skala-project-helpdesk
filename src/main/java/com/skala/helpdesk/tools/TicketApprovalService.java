package com.skala.helpdesk.tools;

import com.skala.helpdesk.config.HelpDeskProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketApprovalService {

    private final TicketRequestRepository tickets;
    private final HelpDeskProperties properties;

    public TicketApprovalService(TicketRequestRepository tickets, HelpDeskProperties properties) {
        this.tickets = tickets;
        this.properties = properties;
    }

    @Transactional
    public TicketView approve(String requestId, String approver, String adminToken) {
        requireAdmin(adminToken);
        TicketRequest ticket = find(requestId);
        ticket.approve(approver);
        return TicketView.from(ticket);
    }

    @Transactional
    public TicketView reject(String requestId, String approver, String adminToken) {
        requireAdmin(adminToken);
        TicketRequest ticket = find(requestId);
        ticket.reject(approver);
        return TicketView.from(ticket);
    }

    @Transactional(readOnly = true)
    public List<TicketView> userTickets(String userId) {
        return tickets.findByUserIdOrderByCreatedAtDesc(userId).stream().map(TicketView::from).toList();
    }

    public void requireAdmin(String supplied) {
        byte[] expected = properties.approval().adminToken().getBytes(StandardCharsets.UTF_8);
        byte[] actual = (supplied == null ? "" : supplied).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, actual)) {
            throw new SecurityException("관리자 승인 토큰이 올바르지 않습니다.");
        }
    }

    private TicketRequest find(String id) {
        return tickets.findById(id).orElseThrow(() -> new IllegalArgumentException("티켓 요청을 찾을 수 없습니다."));
    }

    public record TicketView(String id, String orderId, String userId, String type, String reason,
                             String status, java.time.Instant createdAt, java.time.Instant approvedAt,
                             String approver) {
        static TicketView from(TicketRequest ticket) {
            return new TicketView(ticket.getId(), ticket.getOrderId(), ticket.getUserId(), ticket.getType(),
                    ticket.getReason(), ticket.getStatus(), ticket.getCreatedAt(), ticket.getApprovedAt(),
                    ticket.getApprover());
        }
    }
}
