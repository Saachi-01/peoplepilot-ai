package com.peoplepilot.department;

import com.peoplepilot.audit.AuditService;
import com.peoplepilot.common.exception.ConflictException;
import com.peoplepilot.common.exception.ResourceNotFoundException;
import com.peoplepilot.common.util.TenantContext;
import com.peoplepilot.department.dto.CreateDepartmentRequest;
import com.peoplepilot.department.dto.DepartmentDto;
import com.peoplepilot.employee.EmployeeRepository;
import com.peoplepilot.user.Organization;
import com.peoplepilot.user.OrganizationRepository;
import com.peoplepilot.user.User;
import com.peoplepilot.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final AuditService auditService;

    public DepartmentService(
            DepartmentRepository departmentRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            EmployeeRepository employeeRepository,
            AuditService auditService
    ) {
        this.departmentRepository = departmentRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.employeeRepository = employeeRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<DepartmentDto> listDepartments() {
        UUID orgId = TenantContext.requireOrganizationId();
        return departmentRepository.findByOrganizationIdOrderByNameAsc(orgId).stream()
                .map(dept -> toDto(dept, employeeRepository.countByOrganizationIdAndDepartmentId(orgId, dept.getId())))
                .toList();
    }

    @Transactional
    public DepartmentDto createDepartment(CreateDepartmentRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        UUID actorId = TenantContext.getUserId();

        String normalizedCode = request.code().trim().toUpperCase();
        String trimmedName = request.name().trim();

        if (departmentRepository.existsByOrganizationIdAndCodeIgnoreCase(orgId, normalizedCode)) {
            throw new ConflictException("Department code '" + normalizedCode + "' already exists");
        }
        if (departmentRepository.existsByOrganizationIdAndNameIgnoreCase(orgId, trimmedName)) {
            throw new ConflictException("Department name '" + trimmedName + "' already exists");
        }

        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        Department dept = new Department();
        dept.setOrganization(org);
        dept.setName(trimmedName);
        dept.setCode(normalizedCode);
        dept.setDescription(request.description() != null ? request.description().trim() : null);

        if (request.headUserId() != null) {
            User head = userRepository.findByIdAndOrganizationId(request.headUserId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Department head user not found in organization"));
            dept.setHeadUser(head);
        }

        dept = departmentRepository.save(dept);

        auditService.record(
                orgId,
                actorId,
                "DEPARTMENT_CREATED",
                "DEPARTMENT",
                dept.getId(),
                Map.of("code", dept.getCode(), "name", dept.getName())
        );

        return toDto(dept, 0L);
    }

    private DepartmentDto toDto(Department dept, long employeeCount) {
        return new DepartmentDto(
                dept.getId(),
                dept.getName(),
                dept.getCode(),
                dept.getDescription(),
                dept.getHeadUser() != null ? dept.getHeadUser().getId() : null,
                dept.getHeadUser() != null ? dept.getHeadUser().getFullName() : null,
                employeeCount,
                dept.getCreatedAt()
        );
    }
}
