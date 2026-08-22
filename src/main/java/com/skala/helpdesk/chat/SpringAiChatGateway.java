package com.skala.helpdesk.chat;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

@Component
@ConditionalOnProperty(name = "helpdesk.ai.enabled", havingValue = "true")
public class SpringAiChatGateway implements AiChatGateway {

    private final ChatClient chat;

    public SpringAiChatGateway(ChatClient chat) {
        this.chat = chat;
    }

    @Override
    public String call(String prompt, String conversationId) {
        return chat.prompt().user(prompt)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, conversationId))
                .call().content();
    }

    @Override
    public Flux<String> stream(String prompt, String conversationId) {
        return chat.prompt().user(prompt)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, conversationId))
                .stream().content();
    }
}
