package com.skala.helpdesk.rag;

import com.skala.helpdesk.config.HelpDeskProperties;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeSearchService {

    private static final Set<String> STOP_WORDS = Set.of(
            "어떻게", "알려줘", "해주세요", "해줘", "되나요", "돼요", "관련", "대한", "무엇", "그거", "그럼");

    private final KnowledgeChunkRepository chunks;
    private final HelpDeskProperties properties;

    public KnowledgeSearchService(KnowledgeChunkRepository chunks, HelpDeskProperties properties) {
        this.chunks = chunks;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public List<SearchHit> search(String query, Integer requestedTopK) {
        int topK = requestedTopK == null ? properties.rag().topK()
                : Math.max(1, Math.min(requestedTopK, 20));
        String normalizedQuery = normalize(query);
        Set<String> terms = terms(normalizedQuery);

        return chunks.findAllByOrderByIdAsc().stream()
                .map(chunk -> toHit(chunk, normalizedQuery, terms))
                .filter(hit -> hit.score() >= properties.rag().similarityThreshold())
                .sorted((left, right) -> Double.compare(right.score(), left.score()))
                .limit(topK)
                .toList();
    }

    private SearchHit toHit(KnowledgeChunk chunk, String normalizedQuery, Set<String> queryTerms) {
        String content = normalize(chunk.getTitle() + " " + chunk.getContent());
        Set<String> contentTerms = terms(content);
        long matches = queryTerms.stream().filter(term -> containsRelated(content, contentTerms, term)).count();
        double coverage = queryTerms.isEmpty() ? 0 : (double) matches / queryTerms.size();
        double phraseBoost = !normalizedQuery.isBlank() && content.contains(normalizedQuery) ? 0.35 : 0;
        double titleBoost = queryTerms.stream().anyMatch(normalize(chunk.getTitle())::contains) ? 0.12 : 0;
        double score = Math.min(1.0, coverage * 0.72 + phraseBoost + titleBoost);
        String preview = chunk.getContent().substring(0, Math.min(180, chunk.getContent().length()));
        return new SearchHit(chunk.getId(), chunk.getSource(), chunk.getTitle(), chunk.getVersion(),
                chunk.getDocType(), chunk.getDepartment(), score, preview, chunk.getContent());
    }

    private boolean containsRelated(String content, Set<String> contentTerms, String term) {
        if (content.contains(term)) return true;
        if (term.length() < 2) return contentTerms.contains(term);
        return contentTerms.stream().anyMatch(candidate -> candidate.contains(term) || term.contains(candidate));
    }

    private Set<String> terms(String text) {
        return Arrays.stream(text.split("[^\\p{L}\\p{N}]+"))
                .map(String::trim)
                .filter(term -> term.length() >= 2)
                .filter(term -> !STOP_WORDS.contains(term))
                .collect(Collectors.toCollection(HashSet::new));
    }

    private String normalize(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }
}
