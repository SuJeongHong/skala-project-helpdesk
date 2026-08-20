package com.skala.helpdesk;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class HelpDeskFlowTests {

    @Autowired
    MockMvc mvc;

    @Test
    void policyAnswerAlwaysContainsSource() throws Exception {
        mvc.perform(post("/api/chat")
                        .header("X-User-Id", "demo-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("반품 규정을 알려줘", session())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer", containsString("7일")))
                .andExpect(jsonPath("$.sources[0].document").value("return-policy.md"))
                .andExpect(jsonPath("$.sources[0].version").value("2026.08"))
                .andExpect(jsonPath("$.toolUsed").value(false));
    }

    @Test
    void orderToolChecksOwnershipInsideTool() throws Exception {
        mvc.perform(post("/api/chat")
                        .header("X-User-Id", "demo-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("제 주문 99999 상태를 조회해줘", session())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toolUsed").value(true))
                .andExpect(jsonPath("$.answer", containsString("권한")))
                .andExpect(jsonPath("$.answer", not(containsString("타인 주문 상품"))));
    }

    @Test
    void memoryCombinesPreviousOrderWithFollowUpPolicyQuestion() throws Exception {
        String session = session();
        mvc.perform(post("/api/chat")
                        .header("X-User-Id", "demo-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("제 주문 67890 지금 어디예요?", session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer", containsString("배송 완료")));

        mvc.perform(post("/api/chat")
                        .header("X-User-Id", "demo-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("그럼 그거 반품돼요?", session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toolUsed").value(true))
                .andExpect(jsonPath("$.answer", containsString("주문 67890")))
                .andExpect(jsonPath("$.answer", containsString("7일")))
                .andExpect(jsonPath("$.sources[0].document").value("return-policy.md"));
    }

    @Test
    void ticketRemainsPendingUntilExplicitApproval() throws Exception {
        MvcResult result = mvc.perform(post("/api/chat")
                        .header("X-User-Id", "demo-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("주문 67890 교환 접수해줘", session())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toolUsed").value(true))
                .andExpect(jsonPath("$.pendingApproval.status").value("PENDING_APPROVAL"))
                .andReturn();

        String requestId = JsonPath.read(result.getResponse().getContentAsString(), "$.pendingApproval.requestId");
        mvc.perform(get("/api/tickets").header("X-User-Id", "demo-user"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING_APPROVAL"));

        mvc.perform(post("/api/tickets/approve")
                        .param("requestId", requestId)
                        .header("X-Admin-Token", "test-admin-token")
                        .header("X-Approver", "operator-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.approver").value("operator-1"));
    }

    @Test
    void sensitiveDataIsBlockedBeforeMemoryOrTools() throws Exception {
        mvc.perform(post("/api/chat")
                        .header("X-User-Id", "demo-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("제 주민번호는 900101-1234567 입니다", session())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("민감정보 차단"))
                .andExpect(jsonPath("$.detail", containsString("민감정보")));
    }

    @Test
    void streamEndsWithSourcesAndDoneEvents() throws Exception {
        MvcResult streaming = mvc.perform(post("/api/chat/stream")
                        .header("X-User-Id", "demo-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content(body("반품 규정을 알려줘", session())))
                .andExpect(request().asyncStarted())
                .andReturn();

        mvc.perform(asyncDispatch(streaming))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(content().string(containsString("event:token")))
                .andExpect(content().string(containsString("event:sources")))
                .andExpect(content().string(containsString("return-policy.md")))
                .andExpect(content().string(containsString("event:done")));
    }

    private String body(String question, String sessionId) {
        return "{\"question\":\"" + question + "\",\"sessionId\":\"" + sessionId + "\"}";
    }

    private String session() {
        return "test-" + UUID.randomUUID();
    }
}
