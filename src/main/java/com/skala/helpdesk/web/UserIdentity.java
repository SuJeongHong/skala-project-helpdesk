package com.skala.helpdesk.web;

import java.security.Principal;

final class UserIdentity {

    private UserIdentity() {}

    static String resolve(Principal principal, String header) {
        String value = principal != null ? principal.getName() : header;
        if (value == null || value.isBlank()) value = "demo-user";
        String safe = value.trim().replaceAll("[^\\p{L}\\p{N}._@-]", "_");
        if (safe.isBlank()) throw new IllegalArgumentException("사용자 식별자가 필요합니다.");
        return safe.substring(0, Math.min(120, safe.length()));
    }
}
