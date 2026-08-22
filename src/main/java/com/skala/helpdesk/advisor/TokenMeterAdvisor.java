package com.skala.helpdesk.advisor;

import com.skala.helpdesk.config.HelpDeskProperties;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/** 모델 응답 메타데이터에서 토큰·모델·종료 원인을 추출한다. */
@Component
public class TokenMeterAdvisor implements BaseAdvisor {

    private static final Logger log = LoggerFactory.getLogger(TokenMeterAdvisor.class);
    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 900;
    private final MeterRegistry meters;
    private final HelpDeskProperties properties;

    public TokenMeterAdvisor(MeterRegistry meters, HelpDeskProperties properties) {
        this.meters = meters;
        this.properties = properties;
    }

    @Override
    public ChatClientRequest before(ChatClientRequest request, AdvisorChain chain) {
        return request;
    }

    @Override
    public ChatClientResponse after(ChatClientResponse response, AdvisorChain chain) {
        if (response.chatResponse() == null) return response;
        var metadata = response.chatResponse().getMetadata();
        Usage usage = metadata.getUsage();
        String model = blankAsUnknown(metadata.getModel());
        record("prompt", value(usage.getPromptTokens()), model);
        record("completion", value(usage.getCompletionTokens()), model);
        int total = value(usage.getTotalTokens());
        record("total", total, model);

        String finish = response.chatResponse().getResults().isEmpty() ? "unknown"
                : blankAsUnknown(response.chatResponse().getResult().getMetadata().getFinishReason());
        meters.counter("helpdesk.ai.finish", "reason", finish, "model", model).increment();
        if ("length".equalsIgnoreCase(finish)) log.warn("AI 응답이 토큰 상한에서 종료되었습니다. model={}", model);
        if (total > properties.observability().averageTokenLimit()) {
            meters.counter("helpdesk.ai.token.limit.exceeded", "model", model).increment();
            log.warn("AI 토큰 상한 기준 초과: total={}, limit={}, model={}",
                    total, properties.observability().averageTokenLimit(), model);
        }
        return response;
    }

    private void record(String type, int tokens, String model) {
        meters.counter("helpdesk.ai.tokens", "type", type, "feature", "chat", "model", model)
                .increment(tokens);
    }

    private int value(Integer value) {
        return Objects.requireNonNullElse(value, 0);
    }

    private String blankAsUnknown(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
