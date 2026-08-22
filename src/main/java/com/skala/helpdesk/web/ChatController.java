package com.skala.helpdesk.web;

import com.skala.helpdesk.chat.AnswerDto;
import com.skala.helpdesk.chat.HelpDeskService;
import com.skala.helpdesk.config.HelpDeskProperties;
import com.skala.helpdesk.rag.Source;
import com.skala.helpdesk.tools.ToolOutcome.PendingApproval;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.time.Duration;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final HelpDeskService service;
    private final HelpDeskProperties properties;

    public ChatController(HelpDeskService service, HelpDeskProperties properties) {
        this.service = service;
        this.properties = properties;
    }

    @PostMapping
    public AnswerDto ask(@Valid @RequestBody AskRequest request,
                         Principal principal,
                         @RequestHeader(value = "X-User-Id", required = false) String userHeader) {
        return service.ask(request.question(), UserIdentity.resolve(principal, userHeader), request.sessionId());
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<ChatEvent>> stream(@Valid @RequestBody AskRequest request,
                                                    Principal principal,
                                                    @RequestHeader(value = "X-User-Id", required = false) String userHeader) {
        var answer = service.stream(request.question(), UserIdentity.resolve(principal, userHeader), request.sessionId());
        Flux<ServerSentEvent<ChatEvent>> tokens = answer.content()
                .map(token -> event("token", new ChatEvent(token, null, null, null, null)));
        ServerSentEvent<ChatEvent> sources = event("sources", new ChatEvent(null, answer.sources(),
                answer.toolUsed(), answer.pendingApproval(), answer.warnings()));
        ServerSentEvent<ChatEvent> done = event("done", new ChatEvent(null, null,
                answer.toolUsed(), answer.pendingApproval(), answer.warnings()));
        return tokens.concatWithValues(sources, done)
                .timeout(Duration.ofSeconds(properties.stream().timeoutSeconds()))
                .doOnCancel(() -> System.getLogger(ChatController.class.getName())
                        .log(System.Logger.Level.INFO, "SSE client cancelled conversation=" + answer.conversationId()))
                .onErrorResume(error -> Flux.just(event("error",
                        new ChatEvent("응답이 지연되거나 모델 연결에 실패했습니다.", null, null, null,
                                List.of("stream-error")))));
    }

    @DeleteMapping("/memory")
    public void clearMemory(@RequestHeader(value = "X-Session-Id", defaultValue = "default") String sessionId,
                            Principal principal,
                            @RequestHeader(value = "X-User-Id", required = false) String userHeader) {
        service.clearMemory(UserIdentity.resolve(principal, userHeader), sessionId);
    }

    private ServerSentEvent<ChatEvent> event(String name, ChatEvent data) {
        return ServerSentEvent.<ChatEvent>builder().event(name).data(data).build();
    }

    public record AskRequest(
            @NotBlank(message = "질문을 입력해 주세요.")
            @Size(max = 4000, message = "질문은 4000자 이하여야 합니다.")
            String question,
            @NotBlank(message = "sessionId가 필요합니다.")
            @Size(max = 120, message = "sessionId는 120자 이하여야 합니다.")
            String sessionId) {}

    public record ChatEvent(String content, List<Source> sources, Boolean toolUsed,
                            PendingApproval pendingApproval, List<String> warnings) {}
}
