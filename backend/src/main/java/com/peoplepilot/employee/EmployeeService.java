package com.peoplepilot.employee;

import com.peoplepilot.approvals.ApprovalActionType;
import com.peoplepilot.approvals.ApprovalService;
import com.peoplepilot.audit.AuditService;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.exception.ConflictException;
import com.peoplepilot.common.exception.ForbiddenException;
import com.peoplepilot.common.exception.ResourceNotFoundException;
import com.peoplepilot.common.response.PageResponse;
import com.peoplepilot.common.util.TenantContext;
import com.peoplepilot.department.Department;
import com.peoplepilot.department.DepartmentRepository;
import com.peoplepilot.employee.dto.CreateEmployeeRequest;
import com.peoplepilot.employee.dto.EmployeeDto;
import com.peoplepilot.employee.dto.UpdateEmployeeRequest;
import com.peoplepilot.user.Organization;
import com.peoplepilot.user.OrganizationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class EmployeeService {

    private static final Set<String> HR_ADMIN_ROLES = Set.of(
            "ROLE_SUPER_ADMIN",
            "ROLE_HR_ADMIN",
            "ROLE_HR_MANAGER"
    );

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final OrganizationRepository organizationRepository;
    private final ApprovalService approvalService;
    private final AuditService auditService;

    public EmployeeService(
            EmployeeRepository employeeRepository,
            DepartmentRepository departmentRepository,
            OrganizationRepository organizationRepository,
            ApprovalService approvalService,
            AuditService auditService
    ) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.organizationRepository = organizationRepository;
        this.approvalService = approvalService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<EmployeeDto> listEmployees(
            CustomUserDetails caller,
            String search,
            UUID departmentId,
            EmployeeLifecycleStatus status,
            int page,
            int size
    ) {
        UUID orgId = TenantContext.requireOrganizationId();
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        String normalizedSearch = search == null ? null : search.trim();

        if (hasAnyRole(caller, HR_ADMIN_ROLES) || hasRole(caller, "ROLE_IT_ADMIN")) {
            Page<EmployeeDto> result = employeeRepository
                    .searchEmployees(orgId, normalizedSearch, departmentId, status, PageRequest.of(safePage, safeSize))
                    .map(e -> toDtoForCaller(e, caller));
            return PageResponse.from(result);
        }

        if (hasRole(caller, "ROLE_MANAGER")) {
            Page<EmployeeDto> teamResult = employeeRepository
                    .searchDirectReports(orgId, caller.getUserId(), normalizedSearch, departmentId, status, PageRequest.of(safePage, safeSize))
                    .map(e -> toDtoForCaller(e, caller));
            return PageResponse.from(teamResult);
        }

        List<EmployeeDto> self = employeeRepository.findByUserIdAndOrganizationId(caller.getUserId(), orgId)
                .map(e -> List.of(toDtoForCaller(e, caller)))
                .orElse(List.of());
        return PageResponse.from(new PageImpl<>(self, PageRequest.of(0, safeSize), self.size()));
    }

    @Transactional(readOnly = true)
    public EmployeeDto getEmployee(CustomUserDetails caller, UUID employeeId) {
        UUID orgId = TenantContext.requireOrganizationId();
        Employee employee = employeeRepository.findByIdAndOrganizationId(employeeId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        if (hasAnyRole(caller, HR_ADMIN_ROLES) || hasRole(caller, "ROLE_IT_ADMIN")) {
            return toDtoForCaller(employee, caller);
        }

        boolean isSelf = employee.getUser() != null && employee.getUser().getId().equals(caller.getUserId());
        if (hasRole(caller, "ROLE_MANAGER")) {
            boolean isDirectReport = employee.getReportingManager() != null
                    && employee.getReportingManager().getUser() != null
                    && employee.getReportingManager().getUser().getId().equals(caller.getUserId());
            if (!isSelf && !isDirectReport) {
                throw new ForbiddenException("Managers may only view direct reports or their own profile");
            }
            return toDtoForCaller(employee, caller);
        }

        if (!isSelf) {
            throw new ForbiddenException("Employees may only view their own profile");
        }
        return toDtoForCaller(employee, caller);
    }

    @Transactional
    public EmployeeDto createEmployee(CreateEmployeeRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        UUID actorId = TenantContext.getUserId();

        String normalizedCode = request.employeeCode().trim().toUpperCase();
        String normalizedEmail = request.email().trim().toLowerCase();

        if (employeeRepository.existsByOrganizationIdAndEmployeeCodeIgnoreCase(orgId, normalizedCode)) {
            throw new ConflictException("Employee code '" + normalizedCode + "' already exists in this organization");
        }
        if (employeeRepository.existsByOrganizationIdAndEmailIgnoreCase(orgId, normalizedEmail)) {
            throw new ConflictException("Employee email '" + normalizedEmail + "' already exists in this organization");
        }

        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        Employee employee = new Employee();
        employee.setOrganization(org);
        employee.setEmployeeCode(normalizedCode);
        employee.setFullName(request.fullName().trim());
        employee.setEmail(normalizedEmail);
        employee.setPhone(trimToNull(request.phone()));
        employee.setDesignation(request.designation().trim());
        employee.setJoiningDate(request.joiningDate());
        employee.setEmploymentType(request.employmentType());
        employee.setLocation(trimToNull(request.location()));
        employee.setLifecycleStatus(EmployeeLifecycleStatus.PRE_ONBOARDING);

        if (request.departmentId() != null) {
            Department dept = departmentRepository.findByIdAndOrganizationId(request.departmentId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Department not found in organization"));
            employee.setDepartment(dept);
        }

        if (request.reportingManagerId() != null) {
            Employee manager = employeeRepository.findByIdAndOrganizationId(request.reportingManagerId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Reporting manager not found in organization"));
            employee.setReportingManager(manager);
        }

        employee = employeeRepository.saveAndFlush(employee);

        auditService.record(
                orgId,
                actorId,
                "EMPLOYEE_CREATED",
                "EMPLOYEE",
                employee.getId(),
                Map.of("employeeCode", employee.getEmployeeCode(), "status", employee.getLifecycleStatus().name())
        );

        return toDto(employee);
    }

    @Transactional
    public EmployeeDto updateEmployee(UUID employeeId, UpdateEmployeeRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        UUID actorId = TenantContext.getUserId();

        Employee employee = employeeRepository.findByIdAndOrganizationId(employeeId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        if (!Objects.equals(employee.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(Employee.class, employeeId);
        }

        String normalizedEmail = request.email().trim().toLowerCase();
        if (!employee.getEmail().equalsIgnoreCase(normalizedEmail)
                && employeeRepository.existsByOrganizationIdAndEmailIgnoreCase(orgId, normalizedEmail)) {
            throw new ConflictException("Employee email '" + normalizedEmail + "' is already used in this organization");
        }

        // Resolve referenced entities before mutating `employee` so Hibernate AUTO-flush
        // does not issue multiple UPDATEs and double-increment @Version.
        Department resolvedDepartment = null;
        if (request.departmentId() != null) {
            resolvedDepartment = departmentRepository.findByIdAndOrganizationId(request.departmentId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Department not found in organization"));
        }

        Employee resolvedManager = null;
        if (request.reportingManagerId() != null) {
            if (request.reportingManagerId().equals(employeeId)) {
                throw new IllegalArgumentException("An employee cannot be their own reporting manager");
            }
            resolvedManager = employeeRepository.findByIdAndOrganizationId(request.reportingManagerId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Reporting manager not found in organization"));
        }

        employee.setFullName(request.fullName().trim());
        employee.setEmail(normalizedEmail);
        employee.setPhone(trimToNull(request.phone()));
        employee.setDesignation(request.designation().trim());
        employee.setJoiningDate(request.joiningDate());
        employee.setEmploymentType(request.employmentType());
        employee.setLocation(trimToNull(request.location()));
        employee.setDepartment(resolvedDepartment);
        employee.setReportingManager(resolvedManager);

        if (request.lifecycleStatus() != null && request.lifecycleStatus() != employee.getLifecycleStatus()) {
            approvalService.requireApprovedForTarget(
                    orgId,
                    ApprovalActionType.EMPLOYEE_STATUS_OVERRIDE,
                    employeeId,
                    "Direct lifecycleStatus change requires an APPROVED EMPLOYEE_STATUS_OVERRIDE approval (or use Onboarding/Offboarding workflows)"
            );
            employee.setLifecycleStatus(request.lifecycleStatus());
        }

        employee = employeeRepository.saveAndFlush(employee);

        auditService.record(
                orgId,
                actorId,
                "EMPLOYEE_UPDATED",
                "EMPLOYEE",
                employee.getId(),
                Map.of("employeeCode", employee.getEmployeeCode(), "status", employee.getLifecycleStatus().name(), "version", employee.getVersion())
        );

        return toDto(employee);
    }

    private EmployeeDto toDtoForCaller(Employee e, CustomUserDetails caller) {
        boolean redactPersonalPhone = hasRole(caller, "ROLE_IT_ADMIN") && !hasAnyRole(caller, HR_ADMIN_ROLES);
        return new EmployeeDto(
                e.getId(),
                e.getEmployeeCode(),
                e.getFullName(),
                e.getEmail(),
                redactPersonalPhone ? null : e.getPhone(),
                e.getDepartment() != null ? e.getDepartment().getId() : null,
                e.getDepartment() != null ? e.getDepartment().getName() : null,
                e.getDesignation(),
                e.getReportingManager() != null ? e.getReportingManager().getId() : null,
                e.getReportingManager() != null ? e.getReportingManager().getFullName() : null,
                e.getJoiningDate(),
                e.getEmploymentType(),
                e.getLocation(),
                e.getLifecycleStatus(),
                e.getVersion(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }

    private boolean hasRole(CustomUserDetails caller, String role) {
        return caller.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(role));
    }

    private boolean hasAnyRole(CustomUserDetails caller, Set<String> roles) {
        return caller.getAuthorities().stream().anyMatch(a -> roles.contains(a.getAuthority()));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public EmployeeDto toDto(Employee e) {
        return new EmployeeDto(
                e.getId(),
                e.getEmployeeCode(),
                e.getFullName(),
                e.getEmail(),
                e.getPhone(),
                e.getDepartment() != null ? e.getDepartment().getId() : null,
                e.getDepartment() != null ? e.getDepartment().getName() : null,
                e.getDesignation(),
                e.getReportingManager() != null ? e.getReportingManager().getId() : null,
                e.getReportingManager() != null ? e.getReportingManager().getFullName() : null,
                e.getJoiningDate(),
                e.getEmploymentType(),
                e.getLocation(),
                e.getLifecycleStatus(),
                e.getVersion(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }
}
