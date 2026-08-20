package com.skala.helpdesk.memory;

import com.skala.helpdesk.config.HelpDeskProperties;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConversationMemoryService {

    private final ConversationMessageRepository messages;
    private final HelpDeskProperties properties;

    public ConversationMemoryService(ConversationMessageRepository messages, HelpDeskProperties properties) {
        this.messages = messages;
        this.properties = properties;
    }

    public String conversationId(String tenantId, String userId, String sessionId) {
        return safe(tenantId, "default") + ":" + safe(userId, "anonymous") + ":" + safe(sessionId, "default");
    }

    @Transactional(readOnly = true)
    public List<ConversationMessage> recent(String conversationId) {
        List<ConversationMessage> recent = new ArrayList<>(messages.findByConversationIdOrderByIdDesc(
                conversationId, PageRequest.of(0, properties.memory().maxMessages())));
        Collections.reverse(recent);
        return recent;
    }

    @Transactional
    public void remember(String conversationId, String role, String content) {
        messages.save(new ConversationMessage(conversationId, role, content));
        trim(conversationId);
    }

    @Transactional
    public void clear(String conversationId) {
        messages.deleteByConversationId(conversationId);
    }

    private void trim(String conversationId) {
        List<ConversationMessage> all = messages.findByConversationIdOrderByIdAsc(conversationId);
        int excess = all.size() - properties.memory().maxMessages();
        if (excess > 0) messages.deleteAllInBatch(all.subList(0, excess));
    }

    private String safe(String value, String fallback) {
        String clean = value == null || value.isBlank() ? fallback : value.trim();
        clean = clean.replaceAll("[^\\p{L}\\p{N}._@-]", "_");
        return clean.substring(0, Math.min(120, clean.length()));
    }
}
