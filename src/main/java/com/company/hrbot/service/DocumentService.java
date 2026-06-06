package com.company.hrbot.service;

import com.company.hrbot.model.HrDocument;
import com.company.hrbot.repository.DocumentRepository;
import com.company.hrbot.util.RecursiveTextSplitter;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.List;

@Service
public class DocumentService {

    private final VectorStore vectorStore;
    private final DocumentRepository documentRepository;
    private final JdbcTemplate jdbcTemplate;

    @Value("${document.storage.path}")
    private String storagePath;

    public DocumentService(VectorStore vectorStore, DocumentRepository documentRepository, JdbcTemplate jdbcTemplate) {
        this.vectorStore = vectorStore;
        this.documentRepository = documentRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public HrDocument processAndStore(MultipartFile file, String documentType) {
        try {
            String filename = saveFile(file);
            Path filePath = Paths.get(storagePath, filename);

            HrDocument hrDocument = HrDocument.builder()
                    .fileName(file.getOriginalFilename())
                    .documentType(documentType)
                    .uploadDate(Instant.now())
                    .fileSizeBytes(file.getSize())
                    .isProcessed(false)
                    .build();
            hrDocument = documentRepository.save(hrDocument);

            PagePdfDocumentReader pdfReader = new PagePdfDocumentReader(
                    new FileSystemResource(filePath.toFile()),
                    PdfDocumentReaderConfig.builder()
                            .withPageTopMargin(0)
                            .withPageBottomMargin(0)
                            .withPagesPerDocument(0)
                            .build()
            );

            RecursiveTextSplitter splitter = new RecursiveTextSplitter(600, 20,
                    List.of("\n\n", "\n", ". ", "! ", "? ", "; ", ", ", " "));
            List<Document> chunks = splitter.apply(pdfReader.get());

            final Integer docId = hrDocument.getDocumentId();
            final String originalFileName = file.getOriginalFilename();
            chunks = chunks.stream().map(chunk -> {
                chunk.getMetadata().put("documentId", docId);
                chunk.getMetadata().put("documentName", originalFileName);
                chunk.getMetadata().put("documentType", documentType);
                return chunk.mutate()
                        .text("[" + originalFileName + "] " + chunk.getText())
                        .build();
            }).toList();
            vectorStore.add(chunks);

            hrDocument.setTotalChunks(chunks.size());
            hrDocument.setIsProcessed(true);
            documentRepository.save(hrDocument);
            return hrDocument;
        } catch (Exception e) {
            throw new RuntimeException("Failed to process document: " + e.getMessage(), e);
        }
    }

    public List<HrDocument> getAllDocuments() {
        return documentRepository.findAll();
    }

    public void deleteDocument(Integer documentId) {
        var doc = documentRepository.findById(documentId);
        jdbcTemplate.update("DELETE FROM vector_store WHERE metadata ->> 'documentId' = ?", String.valueOf(documentId));
        documentRepository.deleteById(documentId);
        doc.ifPresent(d -> {
            try {
                Path filePath = Paths.get(storagePath, d.getFileName());
                Files.deleteIfExists(filePath);
            } catch (IOException ignored) {}
        });
    }

    private String saveFile(MultipartFile file) throws IOException {
        String filename = System.currentTimeMillis() + "_" + file.getOriginalFilename();
        Path filePath = Paths.get(storagePath, filename);
        Files.createDirectories(filePath.getParent());
        Files.write(filePath, file.getBytes());
        return filename;
    }
}
