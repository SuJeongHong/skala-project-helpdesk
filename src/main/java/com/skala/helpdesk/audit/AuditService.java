package com.skala.helpdesk.audit;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditEventRepository events;
    private final MeterRegistry meters;

    public AuditService(AuditEventRepository events, MeterRegistry meters) {
        this.events = events;
        this.meters = meters;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void tool(String userId, String conversationId, String toolName,
                     boolean success, long durationMs, String orderId) {
        events.save(new AuditEvent("TOOL", safe(userId), safe(conversationId), toolName,
                success, durationMs, "orderId=" + safe(orderId)));
        meters.counter("helpdesk.tool.calls", "tool", toolName, "success", String.valueOf(success)).increment();
        meters.timer("helpdesk.tool.duration", "tool", toolName).record(durationMs, TimeUnit.MILLISECONDS);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void chat(String userId, String conversationId, boolean success, long durationMs,
                     boolean toolUsed, int sourceCount, boolean fallback) {
        String detail = "toolUsed=%s,sourceCount=%d,fallback=%s".formatted(toolUsed, sourceCount, fallback);
        events.save(new AuditEvent("CHAT", safe(userId), safe(conversationId), "ask",
                success, durationMs, detail));
        meters.counter("helpdesk.chat.requests", "success", String.valueOf(success),
                "fallback", String.valueOf(fallback)).increment();
        meters.timer("helpdesk.chat.duration").record(durationMs, TimeUnit.MILLISECONDS);
    }

    @Transactional(readOnly = true)
    public List<AuditEvent> recent(int limit) {
        return events.findByOrderByCreatedAtDesc(PageRequest.of(0, Math.max(1, Math.min(limit, 200))));
    }

    private String safe(String value) {
        if (value == null) return "unknown";
        return value.replaceAll("[^\\p{L}\\p{N}._:@-]", "_").substring(0, Math.min(128, value.length()));
    }
}
