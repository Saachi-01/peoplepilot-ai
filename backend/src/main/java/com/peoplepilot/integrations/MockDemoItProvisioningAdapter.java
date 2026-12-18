package com.peoplepilot.integrations;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * [MOCK DEMO IT ADAPTER]
 * Persists internal IT provisioning / asset-return / deactivation tickets cleanly
 * with idempotency keys without claiming live Jira/ServiceNow connectivity.
 */
@Component
public class MockDemoItProvisioningAdapter implements ItProvisioningAdapter {

    private static final Logger log = LoggerFactory.getLogger(MockDemoItProvisioningAdapter.class);
    private final ItTicketRepository itTicketRepository;

    public MockDemoItProvisioningAdapter(ItTicketRepository itTicketRepository) {
        this.itTicketRepository = itTicketRepository;
    }

    @Override
    @Transactional
    public ItTicket createTicketIdempotent(
            UUID organizationId,
            UUID employeeId,
            String workflowType,
            UUID workflowId,
            String ticketType,
            String detailsJson,
            UUID approvalId,
            String idempotencyKey
    ) {
        if (idempotencyKey != null) {
            var existing = itTicketRepository.findByOrganizationIdAndIdempotencyKey(organizationId, idempotencyKey);
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        ItTicket ticket = new ItTicket();
        ticket.setOrganizationId(organizationId);
        ticket.setEmployeeId(employeeId);
        ticket.setWorkflowType(workflowType);
        ticket.setWorkflowId(workflowId);
        ticket.setTicketType(ticketType);
        ticket.setExternalRef("DEMO-IT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        ticket.setStatus(approvalId != null && "ACCOUNT_DEACTIVATION".equals(ticketType) ? "AWAITING_APPROVAL" : "OPEN");
        ticket.setPriority("ACCOUNT_DEACTIVATION".equals(ticketType) ? "HIGH" : "MEDIUM");
        ticket.setDetailsJson(detailsJson);
        ticket.setApprovalId(approvalId);
        ticket.setIdempotencyKey(idempotencyKey);

        log.info("[MOCK DEMO IT ADAPTER] Created {} ticket {} for employee {}", ticketType, ticket.getExternalRef(), employeeId);
        return itTicketRepository.save(ticket);
    }
}
