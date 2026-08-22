package com.skala.helpdesk.advisor;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.TimeUnit;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/** 동기 호출과 스트리밍 호출 모두에서 모델 구간 지연을 기록한다. */
@Component
public class AuditAdvisor implements BaseAdvisor {

    public static final String STARTED_NANOS = AuditAdvisor.class.getName() + ".startedNanos";
    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE;
    private final MeterRegistry meters;

    public AuditAdvisor(MeterRegistry meters) {
        this.meters = meters;
    }

    @Override
    public ChatClientRequest before(ChatClientRequest request, AdvisorChain chain) {
        return request.mutate().context(STARTED_NANOS, System.nanoTime()).build();
    }

    @Override
    public ChatClientResponse after(ChatClientResponse response, AdvisorChain chain) {
        Object started = response.context().get(STARTED_NANOS);
        if (started instanceof Long value) {
            meters.timer("helpdesk.ai.latency", "phase", "model")
                    .record(System.nanoTime() - value, TimeUnit.NANOSECONDS);
        }
        return response;
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
