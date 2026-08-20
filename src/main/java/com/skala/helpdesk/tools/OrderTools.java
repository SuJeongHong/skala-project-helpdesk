package com.skala.helpdesk.tools;

import com.skala.helpdesk.audit.AuditService;
import java.time.format.DateTimeFormatter;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OrderTools {

    private final OrderRepository orders;
    private final AuditService audit;

    public OrderTools(OrderRepository orders, AuditService audit) {
        this.orders = orders;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public ToolOutcome orderStatus(String orderId, String userId, String conversationId) {
        long started = System.nanoTime();
        ToolOutcome outcome = orders.findByIdAndUserId(orderId, userId)
                .map(order -> ToolOutcome.success(format(order), "orderStatus", orderId))
                .orElseGet(() -> ToolOutcome.denied(
                        "해당 주문을 찾을 수 없거나 조회 권한이 없습니다.", "orderStatus", orderId));
        audit.tool(userId, conversationId, "orderStatus", outcome.success(), elapsedMs(started), orderId);
        return outcome;
    }

    @Tool(description = "현재 로그인한 고객 소유의 주문번호로 배송 상태와 예상 도착일을 조회할 때만 사용한다. 다른 고객의 주문은 절대 반환하지 않는다.")
    public String orderStatusForAi(
            @ToolParam(description = "숫자로 된 주문번호. 예: 12345") String orderId) {
        return "도구는 서버가 검증한 사용자 컨텍스트가 있을 때만 실행됩니다. API 서비스 경로를 사용하세요. 주문번호=" + orderId;
    }

    private String format(Order order) {
        String arrival = order.getEstimatedArrival() == null ? "미정"
                : order.getEstimatedArrival().format(DateTimeFormatter.ISO_DATE);
        return "주문 %s(%s)의 상태는 %s이며, 예상 도착일은 %s입니다."
                .formatted(order.getId(), order.getItemName(), koreanStatus(order.getStatus()), arrival);
    }

    private String koreanStatus(String value) {
        return switch (value) {
            case "PAID" -> "결제 완료";
            case "PREPARING" -> "상품 준비 중";
            case "SHIPPED" -> "배송 중";
            case "DELIVERED" -> "배송 완료";
            case "CANCELLED" -> "취소";
            default -> value;
        };
    }

    private long elapsedMs(long started) {
        return (System.nanoTime() - started) / 1_000_000;
    }
}
