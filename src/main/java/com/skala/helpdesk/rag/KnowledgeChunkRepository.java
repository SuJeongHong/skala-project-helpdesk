package com.skala.helpdesk.rag;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeChunkRepository extends JpaRepository<KnowledgeChunk, Long> {
    long deleteBySource(String source);
    List<KnowledgeChunk> findAllByOrderByIdAsc();
    List<KnowledgeChunk> findBySourceOrderByPositionAsc(String source);
    boolean existsBySource(String source);
}
