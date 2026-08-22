package com.skala.helpdesk.chat;

import com.skala.helpdesk.audit.AuditService;
import com.skala.helpdesk.config.HelpDeskProperties;
import com.skala.helpdesk.memory.ConversationMemoryService;
import com.skala.helpdesk.memory.ConversationMessage;
import com.skala.helpdesk.rag.KnowledgeSearchService;
import com.skala.helpdesk.rag.SearchHit;
import com.skala.helpdesk.rag.Source;
import com.skala.helpdesk.safety.SafetyService;
import com.skala.helpdesk.tools.OrderTools;
import com.skala.helpdesk.tools.TicketTools;
import com.skala.helpdesk.tools.ToolOutcome;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
public class HelpDeskService {

    private static final Logger log = LoggerFactory.getLogger(HelpDeskService.class);

    private static final Pattern ORDER_ID = Pattern.compile("(?<!\\d)(\\d{4,20})(?!\\d)");
    private static final List<String> POLICY_WORDS = List.of("반품", "환불", "교환", "규정", "정책", "취소");
    private static final List<String> ACTION_WORDS = List.of("접수", "신청", "처리해", "진행해", "바꿔", "환불해", "교환해");

    private final KnowledgeSearchService search;
    private final ConversationMemoryService memory;
    private final SafetyService safety;
    private final OrderTools orderTools;
    private final TicketTools ticketTools;
    private final AuditService audit;
    private final ObjectProvider<AiChatGateway> aiGateways;
    private final HelpDeskProperties properties;

    public HelpDeskService(KnowledgeSearchService search,
                           ConversationMemoryService memory,
                           SafetyService safety,
                           OrderTools orderTools,
                           TicketTools ticketTools,
                           AuditService audit,
                           ObjectProvider<AiChatGateway> aiGateways,
                           HelpDeskProperties properties) {
        this.search = search;
        this.memory = memory;
        this.safety = safety;
        this.orderTools = orderTools;
        this.ticketTools = ticketTools;
        this.audit = audit;
        this.aiGateways = aiGateways;
        this.properties = properties;
    }

    public AnswerDto ask(String question, String userId, String sessionId) {
        long started = System.nanoTime();
        safety.validate(question);
        String conversationId = memory.conversationId("default", userId, sessionId);
        List<ConversationMessage> history = memory.recent(conversationId);
        memory.remember(conversationId, "USER", question.trim());

        ToolOutcome tool = null;
        List<String> warnings = new ArrayList<>();
        boolean policyQuestion = containsAny(question, POLICY_WORDS);
        Optional<String> explicitOrder = extractOrderId(question);
        Optional<String> contextualOrder = explicitOrder.or(() -> hasContextReference(question)
                ? lastOrderId(history) : Optional.empty());

        if (isTicketRequest(question)) {
            if (contextualOrder.isPresent()) {
                String type = question.contains("교환") || question.contains("바꿔") ? "EXCHANGE" : "REFUND";
                tool = ticketTools.requestTicket(contextualOrder.get(), type, question, userId, conversationId);
            } else {
                warnings.add("교환·환불 접수에는 주문번호가 필요합니다.");
            }
        } else if (isOrderLookup(question) && explicitOrder.isPresent()) {
            tool = orderTools.orderStatus(explicitOrder.get(), userId, conversationId);
        } else if (policyQuestion && contextualOrder.isPresent()) {
            tool = orderTools.orderStatus(contextualOrder.get(), userId, conversationId);
        }

        String searchQuery = policyQuestion ? expandPolicyQuery(question, contextualOrder.orElse(null)) : question;
        List<SearchHit> hits = shouldSearch(question, policyQuestion, tool) ? search.search(searchQuery, null) : List.of();
        List<Source> sources = distinctSources(hits);

        String answer = deterministicAnswer(policyQuestion, hits, tool, warnings);
        boolean fallback = true;
        AiChatGateway gateway = properties.ai().enabled() ? aiGateways.getIfAvailable() : null;
        if (gateway != null && (!hits.isEmpty() || tool != null)) {
            try {
                answer = gateway.call(groundedPrompt(question, hits, tool), conversationId);
                fallback = false;
            } catch (RuntimeException failure) {
                log.warn("AI 채팅 호출 실패. 로컬 폴백을 사용합니다. type={}, cause={}",
                        failure.getClass().getSimpleName(), rootMessage(failure));
                warnings.add("AI 모델 연결이 불안정해 검증 가능한 기본 응답으로 전환했습니다.");
            }
        }

        memory.remember(conversationId, "ASSISTANT", answer);
        audit.chat(userId, conversationId, true, elapsedMs(started), tool != null, sources.size(), fallback);
        return new AnswerDto(answer, sources, tool != null, conversationId,
                tool == null ? null : tool.pendingApproval(), List.copyOf(warnings));
    }

    /** 실제 모델 스트림을 사용하며, AI 비활성/장애 시 검증 가능한 로컬 답변을 흘려보낸다. */
    public StreamingAnswer stream(String question, String userId, String sessionId) {
        long started = System.nanoTime();
        Prepared prepared = prepare(question, userId, sessionId);
        AiChatGateway gateway = properties.ai().enabled() ? aiGateways.getIfAvailable() : null;
        if (gateway == null || (prepared.hits().isEmpty() && prepared.tool() == null)) {
            String fallback = prepared.fallbackAnswer();
            completeStream(prepared, fallback, started, true);
            return new StreamingAnswer(tokenize(fallback), prepared.sources(), prepared.tool() != null,
                    prepared.pendingApproval(), prepared.warnings(), prepared.conversationId());
        }

        StringBuilder collected = new StringBuilder();
        Flux<String> content = gateway.stream(groundedPrompt(question, prepared.hits(), prepared.tool()),
                        prepared.conversationId())
                .doOnNext(collected::append)
                .doOnComplete(() -> completeStream(prepared, collected.toString(), started, false))
                .onErrorResume(error -> {
                    log.warn("AI 스트리밍 호출 실패. 로컬 폴백을 사용합니다. type={}, cause={}",
                            error.getClass().getSimpleName(), rootMessage(error));
                    prepared.warnings().add("AI 모델 연결이 불안정해 검증 가능한 기본 응답으로 전환했습니다.");
                    String fallback = prepared.fallbackAnswer();
                    completeStream(prepared, fallback, started, true);
                    return tokenize(fallback);
                });
        return new StreamingAnswer(content, prepared.sources(), prepared.tool() != null,
                prepared.pendingApproval(), prepared.warnings(), prepared.conversationId());
    }

    public void clearMemory(String userId, String sessionId) {
        memory.clear(memory.conversationId("default", userId, sessionId));
    }

    private String groundedPrompt(String question, List<SearchHit> hits, ToolOutcome tool) {
        StringBuilder prompt = new StringBuilder("고객 질문: ").append(question).append("\n\n");
        if (tool != null) prompt.append("검증된 도구 결과:\n").append(tool.message()).append("\n\n");
        if (!hits.isEmpty()) {
            prompt.append("검색된 사내 문서:\n");
            for (SearchHit hit : hits) {
                prompt.append("- [").append(hit.title()).append("/").append(hit.version()).append("] ")
                        .append(hit.content()).append("\n");
            }
        }
        return prompt.toString();
    }

    private Prepared prepare(String question, String userId, String sessionId) {
        safety.validate(question);
        String conversationId = memory.conversationId("default", userId, sessionId);
        List<ConversationMessage> history = memory.recent(conversationId);
        memory.remember(conversationId, "USER", question.trim());
        ToolOutcome tool = null;
        List<String> warnings = new ArrayList<>();
        boolean policyQuestion = containsAny(question, POLICY_WORDS);
        Optional<String> explicitOrder = extractOrderId(question);
        Optional<String> contextualOrder = explicitOrder.or(() -> hasContextReference(question)
                ? lastOrderId(history) : Optional.empty());
        if (isTicketRequest(question)) {
            if (contextualOrder.isPresent()) {
                String type = question.contains("교환") || question.contains("바꿔") ? "EXCHANGE" : "REFUND";
                tool = ticketTools.requestTicket(contextualOrder.get(), type, question, userId, conversationId);
            } else warnings.add("교환·환불 접수에는 주문번호가 필요합니다.");
        } else if (isOrderLookup(question) && explicitOrder.isPresent()) {
            tool = orderTools.orderStatus(explicitOrder.get(), userId, conversationId);
        } else if (policyQuestion && contextualOrder.isPresent()) {
            tool = orderTools.orderStatus(contextualOrder.get(), userId, conversationId);
        }
        String searchQuery = policyQuestion ? expandPolicyQuery(question, contextualOrder.orElse(null)) : question;
        List<SearchHit> hits = shouldSearch(question, policyQuestion, tool) ? search.search(searchQuery, null) : List.of();
        List<Source> sources = distinctSources(hits);
        String fallback = deterministicAnswer(policyQuestion, hits, tool, warnings);
        return new Prepared(conversationId, userId, hits, sources, tool, warnings, fallback);
    }

    private void completeStream(Prepared prepared, String answer, long started, boolean fallback) {
        memory.remember(prepared.conversationId(), "ASSISTANT", answer);
        audit.chat(prepared.userId(), prepared.conversationId(), true, elapsedMs(started),
                prepared.tool() != null, prepared.sources().size(), fallback);
    }

    private Flux<String> tokenize(String answer) {
        return Flux.fromStream(TOKEN.matcher(answer).results().map(MatchResult::group));
    }

    private static final Pattern TOKEN = Pattern.compile("\\S+\\s*");

    public record StreamingAnswer(Flux<String> content, List<Source> sources, boolean toolUsed,
                                  ToolOutcome.PendingApproval pendingApproval, List<String> warnings,
                                  String conversationId) {}

    private record Prepared(String conversationId, String userId, List<SearchHit> hits,
                            List<Source> sources, ToolOutcome tool, List<String> warnings,
                            String fallbackAnswer) {
        ToolOutcome.PendingApproval pendingApproval() {
            return tool == null ? null : tool.pendingApproval();
        }
    }

    private String deterministicAnswer(boolean policyQuestion, List<SearchHit> hits,
                                       ToolOutcome tool, List<String> warnings) {
        if (tool != null && !tool.success()) return tool.message();
        if (tool != null && tool.pendingApproval() != null) return tool.message();

        StringBuilder answer = new StringBuilder();
        if (tool != null) answer.append(tool.message());
        if (policyQuestion && !hits.isEmpty()) {
            if (!answer.isEmpty()) answer.append("\n\n");
            answer.append("사내 규정에서 확인한 내용입니다.\n");
            hits.stream().limit(2).forEach(hit -> answer.append("- ").append(compact(hit.content())).append("\n"));
        }
        if (answer.isEmpty() && !hits.isEmpty()) {
            answer.append("사내 문서에서 확인한 내용입니다.\n");
            hits.stream().limit(2).forEach(hit -> answer.append("- ").append(compact(hit.content())).append("\n"));
        }
        if (answer.isEmpty() && !warnings.isEmpty()) return String.join(" ", warnings);
        if (answer.isEmpty()) {
            return "현재 연결된 사내 문서와 주문 데이터에서 답을 확인하지 못했습니다. 질문을 더 구체적으로 적어 주세요.";
        }
        return answer.toString().trim();
    }

    private String compact(String text) {
        String oneLine = text.replaceAll("\\s+", " ").trim();
        return oneLine.substring(0, Math.min(420, oneLine.length()));
    }

    private List<Source> distinctSources(List<SearchHit> hits) {
        Map<String, Source> unique = new LinkedHashMap<>();
        for (SearchHit hit : hits) unique.putIfAbsent(hit.source() + "@" + hit.version(), hit.toSource());
        return List.copyOf(unique.values());
    }

    private boolean shouldSearch(String question, boolean policyQuestion, ToolOutcome tool) {
        return policyQuestion || tool == null || containsAny(question, List.of("문서", "근거", "출처"));
    }

    private boolean isOrderLookup(String question) {
        String normalized = question.toLowerCase(Locale.ROOT);
        return normalized.contains("주문") && containsAny(normalized, List.of("어디", "상태", "배송", "도착", "조회"));
    }

    private boolean isTicketRequest(String question) {
        return containsAny(question, List.of("교환", "환불", "반품", "바꿔")) && containsAny(question, ACTION_WORDS);
    }

    private boolean hasContextReference(String question) {
        return containsAny(question, List.of("그거", "그건", "그걸", "그 주문", "이 주문", "그러면", "그럼"));
    }

    private boolean containsAny(String value, List<String> words) {
        String normalized = value == null ? "" : value.toLowerCase(Locale.ROOT);
        return words.stream().anyMatch(normalized::contains);
    }

    private Optional<String> extractOrderId(String text) {
        Matcher matcher = ORDER_ID.matcher(text == null ? "" : text);
        return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    private Optional<String> lastOrderId(List<ConversationMessage> history) {
        for (int i = history.size() - 1; i >= 0; i--) {
            Optional<String> found = extractOrderId(history.get(i).getContent());
            if (found.isPresent()) return found;
        }
        return Optional.empty();
    }

    private String expandPolicyQuery(String question, String orderId) {
        return question + " 반품 환불 교환 규정 배송 완료 기간 상품 상태" +
                (orderId == null ? "" : " 주문 " + orderId);
    }

    private long elapsedMs(long started) {
        return (System.nanoTime() - started) / 1_000_000;
    }

    private String rootMessage(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String message = root.getMessage();
        if (message == null || message.isBlank()) return root.getClass().getSimpleName();
        return message.replaceAll("(?i)(bearer\\s+)[^\\s,]+", "$1[redacted]")
                .replaceAll("(?i)(api[_ -]?key[^:]{0,20}:?\\s*)[^\\s,]+", "$1[redacted]");
    }
}
