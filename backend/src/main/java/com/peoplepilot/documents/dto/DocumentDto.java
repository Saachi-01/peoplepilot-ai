package com.peoplepilot.documents.dto;

import com.peoplepilot.documents.DocumentStatus;
import com.peoplepilot.documents.DocumentType;
import com.peoplepilot.documents.EmployeeDocument;

import java.time.Instant;
import java.util.UUID;

public record DocumentDto(
        UUID id,
        UUID employeeId,
        String employeeName,
        String employeeCode,
        DocumentType documentType,
        String fileName,
        String mimeType,
        long fileSizeBytes,
        String sha256Checksum,
        DocumentStatus status,
        String notes,
        UUID reviewedBy,
        Instant reviewedAt,
        Long version,
        Instant createdAt
) {
    public static DocumentDto from(EmployeeDocument d) {
        return new DocumentDto(
                d.getId(),
                d.getEmployee().getId(),
                d.getEmployee().getFullName(),
                d.getEmployee().getEmployeeCode(),
                d.getDocumentType(),
                d.getFileName(),
                d.getMimeType(),
                d.getFileSizeBytes(),
                d.getSha256Checksum(),
                d.getStatus(),
                d.getNotes(),
                d.getReviewedBy(),
                d.getReviewedAt(),
                d.getVersion(),
                d.getCreatedAt()
        );
    }
}
