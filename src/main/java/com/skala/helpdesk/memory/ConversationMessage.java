package com.skala.helpdesk.memory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "conversation_messages", indexes =
        @Index(name = "idx_message_conversation_sequence", columnList = "conversationId,id"))
public class ConversationMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 384)
    private String conversationId;
    @Column(nullable = false, length = 16)
    private String role;
    @Column(nullable = false, length = 12000)
    private String content;
    @Column(nullable = false)
    private Instant createdAt;

    protected ConversationMessage() {}

    public ConversationMessage(String conversationId, String role, String content) {
        this.conversationId = conversationId;
        this.role = role;
        this.content = content;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getConversationId() { return conversationId; }
    public String getRole() { return role; }
    public String getContent() { return content; }
    public Instant getCreatedAt() { return createdAt; }
}
