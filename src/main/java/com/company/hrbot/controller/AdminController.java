package com.company.hrbot.controller;

import com.company.hrbot.dto.DocumentUploadResponse;
import com.company.hrbot.model.HrDocument;
import com.company.hrbot.service.DocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin", description = "Admin operations for document management")
public class AdminController {

    private final DocumentService documentService;

    public AdminController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping("/documents/upload")
    @Operation(summary = "Upload and process PDF document", description = "Upload a PDF document. Spring AI automatically chunks the text and stores embeddings in pgvector.")
    public ResponseEntity<DocumentUploadResponse> uploadDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam("documentType") String documentType) {

        HrDocument doc = documentService.processAndStore(file, documentType);

        return ResponseEntity.ok(new DocumentUploadResponse(
                doc.getDocumentId(),
                doc.getFileName(),
                doc.getTotalChunks(),
                doc.getUploadDate()
        ));
    }

    @GetMapping("/documents")
    @Operation(summary = "List all uploaded documents")
    public ResponseEntity<List<HrDocument>> listDocuments() {
        return ResponseEntity.ok(documentService.getAllDocuments());
    }

    @DeleteMapping("/documents/{documentId}")
    @Operation(summary = "Delete a document")
    public ResponseEntity<Void> deleteDocument(@PathVariable Integer documentId) {
        documentService.deleteDocument(documentId);
        return ResponseEntity.noContent().build();
    }
}
