package com.skala.helpdesk.config;

import com.skala.helpdesk.advisor.AuditAdvisor;
import com.skala.helpdesk.advisor.SafetyAdvisor;
import com.skala.helpdesk.advisor.TokenMeterAdvisor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "helpdesk.ai.enabled", havingValue = "true")
public class AiConfig {

    @Bean
    @ConditionalOnMissingBean(VectorStore.class)
    VectorStore helpDeskVectorStore(EmbeddingModel embeddingModel) {
        return SimpleVectorStore.builder(embeddingModel).build();
    }

    @Bean
    ChatClient helpDeskChatClient(ChatModel chatModel, VectorStore vectorStore,
                                  ChatMemory chatMemory, HelpDeskProperties properties,
                                  AuditAdvisor audit, SafetyAdvisor safety,
                                  TokenMeterAdvisor tokenMeter) {
        SearchRequest searchRequest = SearchRequest.builder()
                .topK(properties.rag().topK())
                .similarityThreshold(properties.rag().similarityThreshold())
                .build();
        return ChatClient.builder(chatModel)
                .defaultSystem("""
                        당신은 SKALA 사내 HelpDesk 상담 어시스턴트다.
                        제공된 사내 문서와 도구 결과만 근거로 한국어로 간결하게 답한다.
                        근거가 없으면 추측하지 말고 확인할 수 없다고 말한다.
                        다른 고객의 데이터는 절대 노출하지 않는다.
                        교환·환불 실행은 반드시 담당자 승인 대기 상태임을 알린다.
                        """)
                .defaultAdvisors(
                        audit,
                        safety,
                        MessageChatMemoryAdvisor.builder(chatMemory).build(),
                        QuestionAnswerAdvisor.builder(vectorStore).searchRequest(searchRequest).build(),
                        tokenMeter)
                .build();
    }
}
