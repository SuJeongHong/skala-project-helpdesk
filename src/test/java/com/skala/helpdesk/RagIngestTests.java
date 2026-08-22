package com.skala.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;

import com.skala.helpdesk.rag.IngestService;
import com.skala.helpdesk.rag.KnowledgeChunkRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;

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

    @Test
    void multipartReingestRunsDeleteAndInsertInOneTransaction() throws Exception {
        String source = "upload-" + UUID.randomUUID() + ".txt";
        MockMultipartFile v1 = new MockMultipartFile("file", source, "text/plain",
                "기존 업로드 규정입니다. ".repeat(120).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        ingest.ingest(v1, "POLICY", "CS", "업로드 규정", "v1");
        assertThat(chunks.findBySourceOrderByPositionAsc(source)).isNotEmpty()
                .allMatch(chunk -> chunk.getVersion().equals("v1"));

        MockMultipartFile v2 = new MockMultipartFile("file", source, "text/plain",
                "새 업로드 규정만 남아야 합니다.".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        ingest.ingest(v2, "POLICY", "CS", "업로드 규정", "v2");

        assertThat(chunks.findBySourceOrderByPositionAsc(source)).hasSize(1)
                .allMatch(chunk -> chunk.getVersion().equals("v2")
                        && chunk.getContent().contains("새 업로드 규정"));
    }
}
