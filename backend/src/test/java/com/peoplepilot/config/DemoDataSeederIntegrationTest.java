package com.peoplepilot.config;

import com.peoplepilot.ai.orchestrator.AgentExecutionRepository;
import com.peoplepilot.ai.orchestrator.AgentExecutionStatus;
import com.peoplepilot.approvals.ApprovalActionType;
import com.peoplepilot.approvals.ApprovalRepository;
import com.peoplepilot.approvals.ApprovalStatus;
import com.peoplepilot.documents.DocumentStatus;
import com.peoplepilot.documents.DocumentType;
import com.peoplepilot.documents.EmployeeDocumentRepository;
import com.peoplepilot.employee.EmployeeLifecycleStatus;
import com.peoplepilot.employee.EmploymentType;
import com.peoplepilot.offboarding.OffboardingStatus;
import com.peoplepilot.offboarding.OffboardingWorkflowRepository;
import com.peoplepilot.onboarding.OnboardingStatus;
import com.peoplepilot.onboarding.OnboardingWorkflowRepository;
import com.peoplepilot.tasks.TaskCategory;
import com.peoplepilot.tasks.TaskStatus;
import com.peoplepilot.tasks.WorkflowTaskRepository;
import com.peoplepilot.tasks.WorkflowType;
import com.peoplepilot.user.OrganizationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "peoplepilot.seed.demo-enabled=true")
class DemoDataSeederIntegrationTest {

    @Autowired
    private DemoDataSeeder demoDataSeeder;

    @Autowired
    private NexoraDemoSeeder nexoraDemoSeeder;

    @Autowired
    private DemoDatasetHelper helper;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OnboardingWorkflowRepository onboardingRepository;

    @Autowired
    private OffboardingWorkflowRepository offboardingRepository;

    @Autowired
    private WorkflowTaskRepository taskRepository;

    @Autowired
    private EmployeeDocumentRepository documentRepository;

    @Autowired
    private ApprovalRepository approvalRepository;

    @Autowired
    private AgentExecutionRepository executionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void demoSeederIsIdempotentAndPopulatesAll24TablesAndAllTestCases() {
        // Re-running must remain idempotent without constraint errors
        demoDataSeeder.run();

        Map<String, Long> counts = helper.collectAll24TableCounts();
        assertThat(counts).hasSize(24);
        counts.forEach((table, count) ->
                assertThat(count)
                        .withFailMessage("Expected table %s to be non-empty", table)
                        .isGreaterThan(0L)
        );

        UUID orgId = organizationRepository.findBySlug("acme-demo").orElseThrow().getId();

        assertThat(onboardingRepository.findAllByOrganizationId(orgId).stream()
                .map(w -> w.getStatus().name()).collect(Collectors.toSet()))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(OnboardingStatus.values()).map(Enum::name).toList());

        assertThat(offboardingRepository.findAllByOrganizationId(orgId).stream()
                .map(w -> w.getStatus().name()).collect(Collectors.toSet()))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(OffboardingStatus.values()).map(Enum::name).toList());

        assertThat(documentRepository.findAllByOrganizationId(orgId).stream()
                .map(d -> d.getDocumentType().name()).collect(Collectors.toSet()))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(DocumentType.values()).map(Enum::name).toList());

        assertThat(documentRepository.findAllByOrganizationId(orgId).stream()
                .map(d -> d.getStatus().name()).collect(Collectors.toSet()))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(DocumentStatus.values()).map(Enum::name).toList());

        assertThat(approvalRepository.findByOrganizationIdOrderByRequestedAtDesc(orgId).stream()
                .map(a -> a.getStatus().name()).collect(Collectors.toSet()))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(ApprovalStatus.values()).map(Enum::name).toList());

        assertThat(approvalRepository.findByOrganizationIdOrderByRequestedAtDesc(orgId).stream()
                .map(a -> a.getActionType().name()).collect(Collectors.toSet()))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(ApprovalActionType.values()).map(Enum::name).toList());

        assertThat(executionRepository.findByOrganizationIdOrderByStartedAtDesc(orgId).stream()
                .map(e -> e.getStatus().name()).collect(Collectors.toSet()))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(AgentExecutionStatus.values()).map(Enum::name).toList());

        var tasks = taskRepository.findFiltered(orgId, null, null, null);
        assertThat(tasks.stream().map(t -> t.getStatus().name()).collect(Collectors.toSet()))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(TaskStatus.values()).map(Enum::name).toList());
        assertThat(tasks.stream().map(t -> t.getCategory().name()).collect(Collectors.toSet()))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(TaskCategory.values()).map(Enum::name).toList());
        assertThat(tasks.stream().map(t -> t.getWorkflowType().name()).collect(Collectors.toSet()))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(WorkflowType.values()).map(Enum::name).toList());

        List<String> lifecycles = jdbcTemplate.queryForList(
                "SELECT DISTINCT lifecycle_status FROM employees WHERE organization_id = ?", String.class, orgId);
        assertThat(Set.copyOf(lifecycles))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(EmployeeLifecycleStatus.values()).map(Enum::name).toList());

        List<String> empTypes = jdbcTemplate.queryForList(
                "SELECT DISTINCT employment_type FROM employees WHERE organization_id = ?", String.class, orgId);
        assertThat(Set.copyOf(empTypes))
                .containsExactlyInAnyOrderElementsOf(java.util.Arrays.stream(EmploymentType.values()).map(Enum::name).toList());

        List<String> toolStatuses = jdbcTemplate.queryForList(
                "SELECT DISTINCT status FROM agent_tool_calls WHERE organization_id = ?", String.class, orgId);
        assertThat(Set.copyOf(toolStatuses)).containsExactlyInAnyOrder("SUCCESS", "FAILED", "TIMEOUT", "BLOCKED_BY_APPROVAL");
    }
}
