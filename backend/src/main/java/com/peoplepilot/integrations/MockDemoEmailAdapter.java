package com.peoplepilot.integrations;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * [MOCK DEMO EMAIL ADAPTER]
 * Renders templated HR communications and records them in `email_logs` without
 * claiming live SMTP/SendGrid delivery. Supports draft vs approval-gated send.
 */
@Component
public class MockDemoEmailAdapter {

    private static final Logger log = LoggerFactory.getLogger(MockDemoEmailAdapter.class);
    private final EmailLogRepository emailLogRepository;

    public MockDemoEmailAdapter(EmailLogRepository emailLogRepository) {
        this.emailLogRepository = emailLogRepository;
    }

    @Transactional
    public EmailLog createDraftOrSend(
            UUID organizationId,
            String recipientEmail,
            String templateName,
            Map<String, String> variables,
            boolean draftOnly,
            UUID approvalId,
            String idempotencyKey
    ) {
        if (idempotencyKey != null) {
            var existing = emailLogRepository.findByOrganizationIdAndIdempotencyKey(organizationId, idempotencyKey);
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        RenderedTemplate rendered = renderTemplate(templateName, variables);
        EmailLog entry = new EmailLog();
        entry.setOrganizationId(organizationId);
        entry.setRecipientEmail(recipientEmail.trim().toLowerCase());
        entry.setTemplateName(templateName);
        entry.setSubject(rendered.subject());
        entry.setBodyPreview(rendered.body());
        entry.setProviderMode("MOCK_DEMO_EMAIL");
        entry.setApprovalId(approvalId);
        entry.setIdempotencyKey(idempotencyKey);
        entry.setStatus(draftOnly ? "DRAFT" : "SENT_DEMO");

        log.info("[MOCK DEMO EMAIL] {} template={} recipient={}", entry.getStatus(), templateName, recipientEmail);
        return emailLogRepository.save(entry);
    }

    private RenderedTemplate renderTemplate(String templateName, Map<String, String> vars) {
        String name = vars.getOrDefault("employeeName", "Team Member");
        String role = vars.getOrDefault("designation", "New Role");
        String joiningDate = vars.getOrDefault("joiningDate", "Upcoming Start Date");
        return switch (templateName.toUpperCase()) {
            case "WELCOME_EMAIL" -> new RenderedTemplate(
                    "Welcome to the team, " + name + "!",
                    "Hi " + name + ", we are excited to welcome you as " + role + " starting " + joiningDate + ". Please upload your onboarding documents in PeoplePilot AI."
            );
            case "DOCUMENT_REMINDER" -> new RenderedTemplate(
                    "Action Required: Pending Onboarding Documents",
                    "Hi " + name + ", please upload your pending onboarding documents prior to " + joiningDate + "."
            );
            case "ORIENTATION_INVITE" -> new RenderedTemplate(
                    "Orientation Session Invitation — " + name,
                    "Hi " + name + ", your Day-1 HR orientation is scheduled for " + joiningDate + "."
            );
            case "EXIT_COMMUNICATION" -> new RenderedTemplate(
                    "Offboarding & Clearance Checklist — " + name,
                    "Hi " + name + ", please review your exit clearance and asset return checklist."
            );
            default -> new RenderedTemplate(
                    "PeoplePilot HR Notification",
                    "Hello " + name + ", you have a new HR workflow update."
            );
        };
    }

    private record RenderedTemplate(String subject, String body) {
    }
}
