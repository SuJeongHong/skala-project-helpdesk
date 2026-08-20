package com.skala.helpdesk.memory;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationMessageRepository extends JpaRepository<ConversationMessage, Long> {
    List<ConversationMessage> findByConversationIdOrderByIdDesc(String conversationId, Pageable pageable);
    long countByConversationId(String conversationId);
    List<ConversationMessage> findByConversationIdOrderByIdAsc(String conversationId);
    void deleteByConversationId(String conversationId);
}
