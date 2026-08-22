package com.skala.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.skala.helpdesk.audit.AuditService;
import com.skala.helpdesk.chat.AiChatGateway;
import com.skala.helpdesk.chat.HelpDeskService;
import com.skala.helpdesk.config.HelpDeskProperties;
import com.skala.helpdesk.memory.ConversationMemoryService;
import com.skala.helpdesk.rag.KnowledgeSearchService;
import com.skala.helpdesk.rag.SearchHit;
import com.skala.helpdesk.safety.SafetyService;
import com.skala.helpdesk.tools.OrderTools;
import com.skala.helpdesk.tools.TicketTools;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class ModelFallbackTests {

    @Test
    @SuppressWarnings("unchecked")
    void modelFailureReturnsGroundedLocalAnswerAndWarning() {
        KnowledgeSearchService search = mock(KnowledgeSearchService.class);
        when(search.search(any(), any())).thenReturn(List.of(new SearchHit(1L, "return-policy.md",
                "반품 규정", "2026.08", "POLICY", "CS", 0.9,
                "배송 후 7일 이내 반품", "배송 후 7일 이내 반품할 수 있습니다.")));
        ConversationMemoryService memory = mock(ConversationMemoryService.class);
        when(memory.conversationId(any(), any(), any())).thenReturn("default:demo-user:fallback");
        when(memory.recent(any())).thenReturn(List.of());
        AiChatGateway gateway = mock(AiChatGateway.class);
        when(gateway.call(any(), any())).thenThrow(new IllegalStateException("injected model outage"));
        ObjectProvider<AiChatGateway> providers = mock(ObjectProvider.class);
        when(providers.getIfAvailable()).thenReturn(gateway);

        HelpDeskProperties properties = new HelpDeskProperties(
                new HelpDeskProperties.Ai(true), new HelpDeskProperties.Rag(5, 0.12, 800, 120),
                new HelpDeskProperties.Memory(20), new HelpDeskProperties.Safety(4000),
                new HelpDeskProperties.Stream(0, 60), new HelpDeskProperties.Observability(1200),
                new HelpDeskProperties.Approval("test"));
        HelpDeskService service = new HelpDeskService(search, memory, mock(SafetyService.class),
                mock(OrderTools.class), mock(TicketTools.class), mock(AuditService.class), providers, properties);

        var answer = service.ask("반품 규정을 알려줘", "demo-user", "fallback");

        assertThat(answer.answer()).contains("7일");
        assertThat(answer.sources()).extracting("document").contains("return-policy.md");
        assertThat(answer.warnings()).anyMatch(value -> value.contains("기본 응답"));
    }
}
