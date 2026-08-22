package com.skala.helpdesk.advisor;

import com.skala.helpdesk.safety.SafetyService;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/** 위험 입력이 Memory/RAG Advisor에 도달하기 전에 차단한다. */
@Component
public class SafetyAdvisor implements BaseAdvisor {

    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 100;
    private final SafetyService safety;

    public SafetyAdvisor(SafetyService safety) {
        this.safety = safety;
    }

    @Override
    public ChatClientRequest before(ChatClientRequest request, AdvisorChain chain) {
        safety.validate(request.prompt().getUserMessage().getText());
        return request;
    }

    @Override
    public ChatClientResponse after(ChatClientResponse response, AdvisorChain chain) {
        return response;
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
