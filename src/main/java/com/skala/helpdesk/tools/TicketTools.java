package com.skala.helpdesk.tools;

import com.skala.helpdesk.audit.AuditService;
import com.skala.helpdesk.tools.ToolOutcome.PendingApproval;
import com.skala.helpdesk.tools.TicketRequest.TicketStatus;
import java.util.Locale;
import java.util.UUID;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class TicketTools {

    private final OrderRepository orders;
    private final TicketRequestRepository tickets;
    private final AuditService audit;

    public TicketTools(OrderRepository orders, TicketRequestRepository tickets, AuditService audit) {
        this.orders = orders;
        this.tickets = tickets;
        this.audit = audit;
    }

    @Transactional
    public ToolOutcome requestTicket(String orderId, String type, String reason,
                                     String userId, String conversationId) {
        long started = System.nanoTime();
        String normalizedType = normalizeType(type);
        if (orders.findByIdAndUserId(orderId, userId).isEmpty()) {
            audit.tool(userId, conversationId, "requestTicket", false, elapsedMs(started), orderId);
            return ToolOutcome.denied("해당 주문을 찾을 수 없거나 티켓 생성 권한이 없습니다.",
                    "requestTicket", orderId);
        }
        TicketRequest ticket = tickets
                .findFirstByOrderIdAndUserIdAndTypeAndStatusOrderByCreatedAtDesc(
                        orderId, userId, normalizedType, TicketStatus.PENDING_APPROVAL.name())
                .orElseGet(() -> tickets.save(new TicketRequest(UUID.randomUUID().toString(), orderId, userId,
                        normalizedType, reason == null || reason.isBlank() ? "고객 요청" : reason.trim())));
        audit.tool(userId, conversationId, "requestTicket", true, elapsedMs(started), orderId);
        String action = normalizedType.equals("EXCHANGE") ? "교환" : "환불";
        return new ToolOutcome(true,
                "%s 요청을 접수했습니다. 실제 티켓 생성 전 담당자 승인이 필요합니다. 요청 ID는 %s입니다."
                        .formatted(action, ticket.getId()),
                "requestTicket", orderId,
                new PendingApproval(ticket.getId(), action, ticket.getStatus()));
    }

    @Tool(description = "고객이 명시적으로 교환 또는 환불 접수를 요청할 때만 승인 대기 요청을 만든다. 단순 규정 질문에는 사용하지 않는다.")
    public String createTicketForAi(
            @ToolParam(description = "숫자로 된 주문번호") String orderId,
            @ToolParam(description = "EXCHANGE 또는 REFUND") String type,
            @ToolParam(description = "고객이 말한 사유") String reason) {
        return "실행에는 서버의 소유자 검증과 승인 게이트가 필요합니다. API 서비스 경로를 사용하세요. "
                + orderId + "/" + type + "/" + reason;
    }

    private String normalizeType(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (normalized.equals("교환")) normalized = "EXCHANGE";
        if (normalized.equals("환불") || normalized.equals("반품")) normalized = "REFUND";
        if (!normalized.equals("EXCHANGE") && !normalized.equals("REFUND")) {
            throw new IllegalArgumentException("티켓 유형은 EXCHANGE 또는 REFUND여야 합니다.");
        }
        return normalized;
    }

    private long elapsedMs(long started) {
        return (System.nanoTime() - started) / 1_000_000;
    }
}
