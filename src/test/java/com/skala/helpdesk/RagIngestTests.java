package com.skala.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;

import com.skala.helpdesk.rag.IngestService;
import com.skala.helpdesk.rag.KnowledgeChunkRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class RagIngestTests {

    @Autowired
    IngestService ingest;

    @Autowired
    KnowledgeChunkRepository chunks;

    @Test
    void reingestDeletesOldChunksBeforeAddingNewVersion() {
        String source = "test-" + UUID.randomUUID() + ".md";
        ingest.ingestText(source, "긴 규정", "v1", "POLICY", "CS", "기존 규정입니다. ".repeat(240));
        assertThat(chunks.findBySourceOrderByPositionAsc(source)).hasSizeGreaterThan(1);

        ingest.ingestText(source, "짧은 규정", "v2", "POLICY", "CS", "새 규정만 남아야 합니다.");
        assertThat(chunks.findBySourceOrderByPositionAsc(source))
                .hasSize(1)
                .allMatch(chunk -> chunk.getVersion().equals("v2") && chunk.getContent().contains("새 규정"));
    }
}
