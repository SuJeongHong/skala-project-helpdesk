package com.skala.helpdesk.rag;

import com.skala.helpdesk.config.HelpDeskProperties;
import java.io.IOException;
import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class IngestService {

    private final KnowledgeChunkRepository repository;
    private final ObjectProvider<VectorStore> vectorStores;
    private final HelpDeskProperties properties;

    public IngestService(KnowledgeChunkRepository repository,
                         ObjectProvider<VectorStore> vectorStores,
                         HelpDeskProperties properties) {
        this.repository = repository;
        this.vectorStores = vectorStores;
        this.properties = properties;
    }

    @Transactional
    public IngestResult ingest(MultipartFile file, String docType, String department,
                               String title, String version) throws IOException {
        String source = safeFilename(file.getOriginalFilename());
        ByteArrayResource resource = namedResource(file.getBytes(), source);
        String text = new TikaDocumentReader(resource).get().stream()
                .map(Document::getText)
                .reduce("", (left, right) -> left + "\n" + right)
                .trim();
        if (text.isBlank()) throw new IllegalArgumentException("문서에서 텍스트를 추출할 수 없습니다.");
        return ingestText(source, defaultValue(title, source), defaultValue(version, LocalDate.now().toString()),
                defaultValue(docType, "POLICY"), defaultValue(department, "CS"), text);
    }

    @Transactional
    public IngestResult ingestText(String source, String title, String version,
                                   String docType, String department, String text) {
        String cleanSource = safeFilename(source);
        repository.deleteBySource(cleanSource);
        repository.flush();

        List<String> pieces = split(text);
        List<KnowledgeChunk> entities = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            entities.add(new KnowledgeChunk(cleanSource, title, version, docType, department, i, pieces.get(i)));
        }
        repository.saveAll(entities);
        syncVectorStore(cleanSource, title, version, docType, department, pieces);
        return new IngestResult(cleanSource, pieces.size(), title, version);
    }

    private void syncVectorStore(String source, String title, String version,
                                 String docType, String department, List<String> pieces) {
        VectorStore vectorStore = vectorStores.getIfAvailable();
        if (vectorStore == null) return;
        vectorStore.delete("source == '" + source.replace("'", "''") + "'");
        List<Document> documents = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("source", source);
            metadata.put("title", title);
            metadata.put("version", version);
            metadata.put("docType", docType);
            metadata.put("department", department);
            metadata.put("position", i);
            documents.add(new Document(stableDocumentId(source, i), pieces.get(i), metadata));
        }
        vectorStore.add(documents);
    }

    @Transactional(readOnly = true)
    public void synchronizeVectorIndex() {
        VectorStore vectorStore = vectorStores.getIfAvailable();
        if (vectorStore == null) return;
        List<KnowledgeChunk> storedChunks = repository.findAllByOrderByIdAsc();
        storedChunks.stream()
                .map(KnowledgeChunk::getSource)
                .distinct()
                .forEach(source -> vectorStore.delete("source == '" + source.replace("'", "''") + "'"));
        List<Document> documents = storedChunks.stream().map(chunk -> {
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("source", chunk.getSource());
            metadata.put("title", chunk.getTitle());
            metadata.put("version", chunk.getVersion());
            metadata.put("docType", chunk.getDocType());
            metadata.put("department", chunk.getDepartment());
            metadata.put("position", chunk.getPosition());
            return new Document(stableDocumentId(chunk.getSource(), chunk.getPosition()),
                    chunk.getContent(), metadata);
        }).toList();
        if (!documents.isEmpty()) vectorStore.add(documents);
    }

    private String stableDocumentId(String source, int position) {
        return UUID.nameUUIDFromBytes((source + "#" + position).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private List<String> split(String input) {
        String text = input.replace("\r\n", "\n").replaceAll("[ \\t]+", " ").trim();
        int size = properties.rag().chunkSize();
        int overlap = properties.rag().chunkOverlap();
        List<String> result = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(text.length(), start + size);
            if (end < text.length()) {
                int paragraph = text.lastIndexOf("\n", end);
                int sentence = Math.max(text.lastIndexOf(". ", end), text.lastIndexOf("다. ", end));
                int boundary = Math.max(paragraph, sentence < 0 ? -1 : sentence + 2);
                if (boundary > start + size / 2) end = boundary;
            }
            String chunk = text.substring(start, end).trim();
            if (!chunk.isBlank()) result.add(chunk);
            if (end >= text.length()) break;
            start = Math.max(start + 1, end - overlap);
        }
        return result;
    }

    private ByteArrayResource namedResource(byte[] bytes, String filename) {
        return new ByteArrayResource(bytes) {
            @Override public String getFilename() { return filename; }
        };
    }

    private String safeFilename(String value) {
        String name = defaultValue(value, "document.txt").replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[^\\p{L}\\p{N}._-]", "_");
        if (name.isBlank() || name.equals(".") || name.equals("..")) return "document.txt";
        return name;
    }

    private String defaultValue(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
