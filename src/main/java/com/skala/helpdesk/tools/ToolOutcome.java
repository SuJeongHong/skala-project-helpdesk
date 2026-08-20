package com.skala.helpdesk.tools;

public record ToolOutcome(boolean success, String message, String toolName, String orderId,
                          PendingApproval pendingApproval) {

    public static ToolOutcome success(String message, String toolName, String orderId) {
        return new ToolOutcome(true, message, toolName, orderId, null);
    }

    public static ToolOutcome denied(String message, String toolName, String orderId) {
        return new ToolOutcome(false, message, toolName, orderId, null);
    }

    public record PendingApproval(String requestId, String action, String status) {}
}
