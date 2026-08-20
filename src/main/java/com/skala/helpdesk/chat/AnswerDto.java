package com.skala.helpdesk.chat;

import com.skala.helpdesk.rag.Source;
import com.skala.helpdesk.tools.ToolOutcome.PendingApproval;
import java.util.List;

public record AnswerDto(
        String answer,
        List<Source> sources,
        boolean toolUsed,
        String conversationId,
        PendingApproval pendingApproval,
        List<String> warnings) {}
