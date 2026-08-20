package com.skala.helpdesk.rag;

public record SearchHit(
        Long id,
        String source,
        String title,
        String version,
        String docType,
        String department,
        double score,
        String preview,
        String content) {

    public Source toSource() {
        return new Source(source, title, version, Math.round(score * 1000.0) / 1000.0);
    }
}
