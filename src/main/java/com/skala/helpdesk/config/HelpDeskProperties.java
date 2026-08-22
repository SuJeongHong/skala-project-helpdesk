package com.skala.helpdesk.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "helpdesk")
public record HelpDeskProperties(
        Ai ai,
        Rag rag,
        Memory memory,
        Safety safety,
        Stream stream,
        Observability observability,
        Approval approval) {

    public HelpDeskProperties {
        ai = ai == null ? new Ai(false) : ai;
        rag = rag == null ? new Rag(5, 0.12, 800, 120) : rag;
        memory = memory == null ? new Memory(20) : memory;
        safety = safety == null ? new Safety(4000) : safety;
        stream = stream == null ? new Stream(12, 60) : stream;
        observability = observability == null ? new Observability(1200) : observability;
        approval = approval == null ? new Approval("dev-admin-token") : approval;
    }

    public record Ai(boolean enabled) {}

    public record Rag(int topK, double similarityThreshold, int chunkSize, int chunkOverlap) {
        public Rag {
            if (topK < 1) topK = 5;
            if (similarityThreshold < 0 || similarityThreshold > 1) similarityThreshold = 0.12;
            if (chunkSize < 200) chunkSize = 800;
            if (chunkOverlap < 0 || chunkOverlap >= chunkSize) chunkOverlap = 120;
        }
    }

    public record Memory(int maxMessages) {
        public Memory {
            if (maxMessages < 2) maxMessages = 20;
        }
    }

    public record Safety(int maxQuestionChars) {
        public Safety {
            if (maxQuestionChars < 100) maxQuestionChars = 4000;
        }
    }

    public record Stream(long tokenDelayMs, long timeoutSeconds) {
        public Stream {
            if (tokenDelayMs < 0) tokenDelayMs = 0;
            if (timeoutSeconds < 1) timeoutSeconds = 60;
        }
    }

    public record Observability(int averageTokenLimit) {
        public Observability {
            if (averageTokenLimit < 1) averageTokenLimit = 1200;
        }
    }

    public record Approval(String adminToken) {
        public Approval {
            if (adminToken == null || adminToken.isBlank()) adminToken = "dev-admin-token";
        }
    }
}
