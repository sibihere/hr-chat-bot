package com.company.hrbot.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "documents")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HrDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "document_id")
    private Integer documentId;

    @Column(name = "file_name", nullable = false, length = 500)
    private String fileName;

    @Column(name = "document_type", length = 50)
    private String documentType;

    @Column(name = "total_chunks")
    private Integer totalChunks;

    @Column(name = "upload_date")
    private Instant uploadDate;

    @Builder.Default
    @Column(name = "is_processed")
    private Boolean isProcessed = false;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;
}
