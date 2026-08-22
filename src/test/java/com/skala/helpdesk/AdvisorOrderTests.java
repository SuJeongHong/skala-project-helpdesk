package com.skala.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;

import com.skala.helpdesk.advisor.AuditAdvisor;
import com.skala.helpdesk.advisor.SafetyAdvisor;
import com.skala.helpdesk.advisor.TokenMeterAdvisor;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.advisor.api.Advisor;

class AdvisorOrderTests {

    @Test
    void safetyRunsBeforeMemoryAndTokenMeterRunsAfterRag() {
        assertThat(AuditAdvisor.ORDER).isLessThan(SafetyAdvisor.ORDER);
        assertThat(SafetyAdvisor.ORDER).isLessThan(Advisor.DEFAULT_CHAT_MEMORY_PRECEDENCE_ORDER);
        assertThat(TokenMeterAdvisor.ORDER).isGreaterThan(Advisor.DEFAULT_CHAT_MEMORY_PRECEDENCE_ORDER);
    }
}
