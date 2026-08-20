package com.skala.helpdesk.rag;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "knowledge_chunks",
        indexes = @Index(name = "idx_chunk_source", columnList = "source"),
        uniqueConstraints = @UniqueConstraint(name = "uk_chunk_source_position", columnNames = {"source", "position"}))
public class KnowledgeChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 512)
    private String source;

    @Column(nullable = false, length = 512)
    private String title;

    @Column(nullable = false, length = 64)
    private String version;

    @Column(nullable = false, length = 64)
    private String docType;

    @Column(nullable = false, length = 128)
    private String department;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false, length = 12000)
    private String content;

    protected KnowledgeChunk() {}

    public KnowledgeChunk(String source, String title, String version, String docType,
                          String department, int position, String content) {
        this.source = source;
        this.title = title;
        this.version = version;
        this.docType = docType;
        this.department = department;
        this.position = position;
        this.content = content;
    }

    public Long getId() { return id; }
    public String getSource() { return source; }
    public String getTitle() { return title; }
    public String getVersion() { return version; }
    public String getDocType() { return docType; }
    public String getDepartment() { return department; }
    public int getPosition() { return position; }
    public String getContent() { return content; }
}
