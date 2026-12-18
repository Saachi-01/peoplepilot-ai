package com.peoplepilot.documents;

import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.response.ApiResponse;
import com.peoplepilot.documents.dto.DocumentDto;
import com.peoplepilot.documents.dto.DocumentOverrideRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@Tag(name = "Documents", description = "Secure employee document upload, review, and approval-gated overrides")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping("/documents")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'MANAGER', 'EMPLOYEE')")
    @Operation(summary = "List documents visible to the authenticated user")
    public ResponseEntity<ApiResponse<List<DocumentDto>>> listAll(@AuthenticationPrincipal CustomUserDetails caller) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.listDocuments(caller)));
    }

    @GetMapping("/employees/{employeeId}/documents")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'MANAGER', 'EMPLOYEE')")
    @Operation(summary = "List documents belonging to an employee")
    public ResponseEntity<ApiResponse<List<DocumentDto>>> listForEmployee(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID employeeId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.listForEmployee(caller, employeeId)));
    }

    @PostMapping(value = "/documents/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'MANAGER', 'EMPLOYEE')")
    @Operation(summary = "Upload an employee document")
    public ResponseEntity<ApiResponse<DocumentDto>> upload(
            @AuthenticationPrincipal CustomUserDetails caller,
            @RequestParam UUID employeeId,
            @RequestParam DocumentType documentType,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(documentService.upload(caller, employeeId, documentType, file)));
    }

    @GetMapping("/documents/{id}/download")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'MANAGER', 'EMPLOYEE')")
    @Operation(summary = "Download an employee document binary")
    public ResponseEntity<byte[]> download(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id
    ) {
        DocumentService.DownloadedDocument doc = documentService.download(caller, id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(doc.fileName()).build().toString())
                .contentType(MediaType.parseMediaType(doc.mimeType()))
                .body(doc.bytes());
    }

    @PostMapping("/documents/{id}/override-status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    @Operation(summary = "Override document status (requires APPROVED DOCUMENT_STATUS_OVERRIDE approval)")
    public ResponseEntity<ApiResponse<DocumentDto>> overrideStatus(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @Valid @RequestBody DocumentOverrideRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.overrideStatus(caller, id, request)));
    }

    @PostMapping("/documents/{id}/review")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    @Operation(summary = "Verify or reject an uploaded document")
    public ResponseEntity<ApiResponse<DocumentDto>> review(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @Valid @RequestBody DocumentOverrideRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                documentService.verifyDocument(caller, id, request.newStatus(), request.version(), request.notes())
        ));
    }
}
