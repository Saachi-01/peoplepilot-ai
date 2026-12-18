package com.peoplepilot.documents;

import com.peoplepilot.approvals.ApprovalActionType;
import com.peoplepilot.approvals.ApprovalService;
import com.peoplepilot.audit.AuditService;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.exception.ForbiddenException;
import com.peoplepilot.common.exception.ResourceNotFoundException;
import com.peoplepilot.common.util.TenantContext;
import com.peoplepilot.documents.dto.DocumentDto;
import com.peoplepilot.documents.dto.DocumentOverrideRequest;
import com.peoplepilot.employee.Employee;
import com.peoplepilot.employee.EmployeeRepository;
import com.peoplepilot.integrations.DocumentStorageProvider;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class DocumentService {

    private static final Set<String> HR_ROLES = Set.of("ROLE_SUPER_ADMIN", "ROLE_HR_ADMIN", "ROLE_HR_MANAGER");

    private final EmployeeDocumentRepository documentRepository;
    private final EmployeeRepository employeeRepository;
    private final DocumentStorageProvider storageProvider;
    private final ApprovalService approvalService;
    private final AuditService auditService;

    public DocumentService(
            EmployeeDocumentRepository documentRepository,
            EmployeeRepository employeeRepository,
            DocumentStorageProvider storageProvider,
            ApprovalService approvalService,
            AuditService auditService
    ) {
        this.documentRepository = documentRepository;
        this.employeeRepository = employeeRepository;
        this.storageProvider = storageProvider;
        this.approvalService = approvalService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<DocumentDto> listDocuments(CustomUserDetails caller) {
        UUID orgId = TenantContext.requireOrganizationId();
        if (hasAnyRole(caller, HR_ROLES)) {
            return documentRepository.findAllByOrganizationId(orgId).stream()
                    .filter(d -> d.getOrganizationId().equals(orgId))
                    .map(DocumentDto::from)
                    .toList();
        }
        if (hasRole(caller, "ROLE_MANAGER")) {
            return documentRepository.findByManagerTeam(orgId, caller.getUserId()).stream()
                    .map(DocumentDto::from)
                    .toList();
        }
        if (hasRole(caller, "ROLE_EMPLOYEE")) {
            return documentRepository.findBySelfUser(orgId, caller.getUserId()).stream()
                    .map(DocumentDto::from)
                    .toList();
        }
        throw new ForbiddenException("Your role does not have access to employee documents");
    }

    @Transactional(readOnly = true)
    public List<DocumentDto> listForEmployee(CustomUserDetails caller, UUID employeeId) {
        UUID orgId = TenantContext.requireOrganizationId();
        Employee employee = employeeRepository.findByIdAndOrganizationId(employeeId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        enforceEmployeeDocAccess(caller, employee, false);
        return documentRepository.findByOrgAndEmployee(orgId, employeeId).stream()
                .map(DocumentDto::from)
                .toList();
    }

    @Transactional
    public DocumentDto upload(CustomUserDetails caller, UUID employeeId, DocumentType documentType, MultipartFile file) {
        UUID orgId = TenantContext.requireOrganizationId();
        Employee employee = employeeRepository.findByIdAndOrganizationId(employeeId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        enforceEmployeeDocAccess(caller, employee, true);

        DocumentStorageProvider.StoredDocument stored = storageProvider.store(
                orgId.toString(),
                employeeId.toString(),
                file
        );

        EmployeeDocument doc = new EmployeeDocument();
        doc.setOrganizationId(orgId);
        doc.setEmployee(employee);
        doc.setDocumentType(documentType);
        doc.setFileName(stored.sanitizedFileName());
        doc.setStorageKey(stored.storageKey());
        doc.setMimeType(stored.mimeType());
        doc.setFileSizeBytes(stored.fileSizeBytes());
        doc.setSha256Checksum(stored.sha256Checksum());
        doc.setStatus(DocumentStatus.UPLOADED);

        doc = documentRepository.saveAndFlush(doc);

        auditService.record(
                orgId,
                caller.getUserId(),
                "DOCUMENT_UPLOADED",
                "EMPLOYEE_DOCUMENT",
                doc.getId(),
                Map.of("employeeId", employeeId.toString(), "documentType", documentType.name(), "provider", storageProvider.providerMode())
        );

        return DocumentDto.from(doc);
    }

    @Transactional
    public DocumentDto verifyDocument(CustomUserDetails caller, UUID documentId, DocumentStatus status, Long version, String notes) {
        if (!hasAnyRole(caller, HR_ROLES)) {
            throw new ForbiddenException("Only HR administrators may review document status");
        }
        if (status == DocumentStatus.OVERRIDDEN) {
            throw new ForbiddenException("Document status override must go through /override-status with an APPROVED approval");
        }
        UUID orgId = TenantContext.requireOrganizationId();
        EmployeeDocument doc = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        if (!Objects.equals(doc.getVersion(), version)) {
            throw new ObjectOptimisticLockingFailureException(EmployeeDocument.class, documentId);
        }

        doc.setStatus(status);
        doc.setNotes(notes);
        doc.setReviewedBy(caller.getUserId());
        doc.setReviewedAt(Instant.now());
        doc = documentRepository.saveAndFlush(doc);
        return DocumentDto.from(doc);
    }

    @Transactional
    public DocumentDto overrideStatus(CustomUserDetails caller, UUID documentId, DocumentOverrideRequest request) {
        if (!hasAnyRole(caller, HR_ROLES)) {
            throw new ForbiddenException("Only HR administrators may override document status");
        }
        UUID orgId = TenantContext.requireOrganizationId();
        EmployeeDocument doc = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));

        if (!Objects.equals(doc.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(EmployeeDocument.class, documentId);
        }

        approvalService.requireApprovedForTarget(
                orgId,
                ApprovalActionType.DOCUMENT_STATUS_OVERRIDE,
                documentId,
                "Document status override requires an APPROVED DOCUMENT_STATUS_OVERRIDE approval"
        );

        doc.setStatus(request.newStatus());
        doc.setNotes(request.notes());
        doc.setReviewedBy(caller.getUserId());
        doc.setReviewedAt(Instant.now());
        doc = documentRepository.saveAndFlush(doc);

        auditService.record(
                orgId,
                caller.getUserId(),
                "DOCUMENT_STATUS_OVERRIDDEN",
                "EMPLOYEE_DOCUMENT",
                doc.getId(),
                Map.of("newStatus", request.newStatus().name())
        );

        return DocumentDto.from(doc);
    }

    @Transactional(readOnly = true)
    public DownloadedDocument download(CustomUserDetails caller, UUID documentId) {
        UUID orgId = TenantContext.requireOrganizationId();
        EmployeeDocument doc = documentRepository.findByIdAndOrganizationId(documentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        enforceEmployeeDocAccess(caller, doc.getEmployee(), false);
        byte[] content = storageProvider.load(doc.getStorageKey());
        return new DownloadedDocument(doc.getFileName(), doc.getMimeType(), content);
    }

    private void enforceEmployeeDocAccess(CustomUserDetails caller, Employee employee, boolean isUpload) {
        if (hasAnyRole(caller, HR_ROLES)) {
            return;
        }
        boolean isSelf = employee.getUser() != null && employee.getUser().getId().equals(caller.getUserId());
        if (hasRole(caller, "ROLE_MANAGER")) {
            boolean isDirectReport = employee.getReportingManager() != null
                    && employee.getReportingManager().getUser() != null
                    && employee.getReportingManager().getUser().getId().equals(caller.getUserId());
            if (isSelf || (!isUpload && isDirectReport)) {
                return;
            }
            throw new ForbiddenException("Managers may only view direct reports' documents or upload their own");
        }
        if (hasRole(caller, "ROLE_EMPLOYEE") && isSelf) {
            return;
        }
        throw new ForbiddenException("Not authorized to access documents for this employee");
    }

    private boolean hasRole(CustomUserDetails caller, String role) {
        return caller.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(role));
    }

    private boolean hasAnyRole(CustomUserDetails caller, Set<String> roles) {
        return caller.getAuthorities().stream().anyMatch(a -> roles.contains(a.getAuthority()));
    }

    public record DownloadedDocument(String fileName, String mimeType, byte[] bytes) {
    }
}
