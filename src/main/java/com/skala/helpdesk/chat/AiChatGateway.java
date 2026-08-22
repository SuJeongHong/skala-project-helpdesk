package com.skala.helpdesk.chat;

import reactor.core.publisher.Flux;

/** 모델 공급자와 업무 서비스를 분리하여 장애 주입과 폴백 검증이 가능하게 한다. */
public interface AiChatGateway {
    String call(String prompt, String conversationId);
    Flux<String> stream(String prompt, String conversationId);
}
