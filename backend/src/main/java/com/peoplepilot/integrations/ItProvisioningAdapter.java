package com.peoplepilot.integrations;

import java.util.UUID;

public interface ItProvisioningAdapter {
    ItTicket createTicketIdempotent(
            UUID organizationId,
            UUID employeeId,
            String workflowType,
            UUID workflowId,
            String ticketType,
            String detailsJson,
            UUID approvalId,
            String idempotencyKey
    );
}
