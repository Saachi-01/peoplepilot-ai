package com.peoplepilot.employee;

import com.peoplepilot.department.Department;
import com.peoplepilot.department.DepartmentRepository;
import com.peoplepilot.user.Organization;
import com.peoplepilot.user.OrganizationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class EmployeeRepositoryTest {

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Test
    void isolatesEmployeeSearchByOrganization() {
        Organization orgA = saveOrg("Org A", "org-a");
        Organization orgB = saveOrg("Org B", "org-b");

        Department engA = saveDept(orgA, "Engineering", "ENG");
        Department engB = saveDept(orgB, "Engineering", "ENG");

        saveEmployee(orgA, engA, "EMP-1", "Rahul Sharma", "rahul@orga.com", "Backend Developer");
        saveEmployee(orgB, engB, "EMP-1", "Priya Verma", "priya@orgb.com", "Backend Developer");

        Page<Employee> orgAResults = employeeRepository.searchEmployees(
                orgA.getId(), "Backend", null, null, PageRequest.of(0, 10)
        );

        assertThat(orgAResults.getTotalElements()).isEqualTo(1);
        assertThat(orgAResults.getContent().get(0).getFullName()).isEqualTo("Rahul Sharma");
        assertThat(employeeRepository.findByIdAndOrganizationId(
                orgAResults.getContent().get(0).getId(), orgB.getId()
        )).isEmpty();
    }

    private Organization saveOrg(String name, String slug) {
        Organization org = new Organization();
        org.setName(name);
        org.setSlug(slug);
        org.setActive(true);
        return organizationRepository.save(org);
    }

    private Department saveDept(Organization org, String name, String code) {
        Department d = new Department();
        d.setOrganization(org);
        d.setName(name);
        d.setCode(code);
        return departmentRepository.save(d);
    }

    private Employee saveEmployee(Organization org, Department dept, String code, String name, String email, String designation) {
        Employee e = new Employee();
        e.setOrganization(org);
        e.setDepartment(dept);
        e.setEmployeeCode(code);
        e.setFullName(name);
        e.setEmail(email);
        e.setDesignation(designation);
        e.setJoiningDate(LocalDate.now().plusDays(10));
        e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setLifecycleStatus(EmployeeLifecycleStatus.PRE_ONBOARDING);
        return employeeRepository.save(e);
    }
}
