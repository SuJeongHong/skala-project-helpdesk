package com.skala.helpdesk.web;

import com.skala.helpdesk.audit.AuditEvent;
import com.skala.helpdesk.audit.AuditService;
import com.skala.helpdesk.rag.IngestResult;
import com.skala.helpdesk.rag.IngestService;
import com.skala.helpdesk.rag.KnowledgeSearchService;
import com.skala.helpdesk.rag.SearchHit;
import com.skala.helpdesk.tools.TicketApprovalService;
import java.io.IOException;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final IngestService ingest;
    private final KnowledgeSearchService search;
    private final AuditService audit;
    private final TicketApprovalService approvals;

    public AdminController(IngestService ingest, KnowledgeSearchService search,
                           AuditService audit, TicketApprovalService approvals) {
        this.ingest = ingest;
        this.search = search;
        this.audit = audit;
        this.approvals = approvals;
    }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public IngestResult ingest(@RequestPart("file") MultipartFile file,
                               @RequestParam(defaultValue = "POLICY") String docType,
                               @RequestParam(defaultValue = "CS") String department,
                               @RequestParam(required = false) String title,
                               @RequestParam(required = false) String version,
                               @RequestHeader("X-Admin-Token") String adminToken) throws IOException {
        approvals.requireAdmin(adminToken);
        if (file.isEmpty()) throw new IllegalArgumentException("업로드할 문서를 선택해 주세요.");
        return ingest.ingest(file, docType, department, title, version);
    }

    @GetMapping("/chunks")
    public List<SearchHit> inspect(@RequestParam String q,
                                   @RequestParam(defaultValue = "5") int topK,
                                   @RequestHeader("X-Admin-Token") String adminToken) {
        approvals.requireAdmin(adminToken);
        return search.search(q, topK);
    }

    @GetMapping("/audits")
    public List<AuditEvent> audits(@RequestParam(defaultValue = "50") int limit,
                                   @RequestHeader("X-Admin-Token") String adminToken) {
        approvals.requireAdmin(adminToken);
        return audit.recent(limit);
    }
}
