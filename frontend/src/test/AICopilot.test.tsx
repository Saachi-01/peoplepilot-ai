import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from '@/store/AuthContext';
import { AICopilot } from '@/pages/AICopilot';

function seedHrAuth() {
  localStorage.setItem(
    'peoplepilot_auth',
    JSON.stringify({
      accessToken: 'jwt-token',
      refreshToken: 'refresh-token',
      tokenType: 'Bearer',
      expiresInMs: 900000,
      user: {
        id: 'u1',
        organizationId: 'org1',
        organizationName: 'Acme Corp',
        organizationSlug: 'acme-demo',
        email: 'hr@acme.io',
        fullName: 'Priya Nair',
        roles: ['HR_ADMIN'],
      },
    })
  );
}

function renderCopilot() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <AuthProvider>
        <MemoryRouter>
          <AICopilot />
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

describe('AICopilot Page', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    seedHrAuth();
  });

  it('executes copilot command and renders timeline, tool calls, and inline approval cards', async () => {
    const messages: Array<{ id: string; senderRole: string; content: string; executionId: string | null; createdAt: string }> = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      if (url.endsWith('/ai/sessions')) {
        return new Response(JSON.stringify({ success: true, data: [], error: null, timestamp: '' }), { status: 200 });
      }
      if (url.includes('/ai/sessions/') && url.endsWith('/messages')) {
        return new Response(JSON.stringify({ success: true, data: messages, error: null, timestamp: '' }), { status: 200 });
      }
      if (url.includes('/approvals?status=PENDING')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: [
              {
                id: 'app-99',
                actionType: 'OFFBOARDING_ACCOUNT_DEACTIVATION',
                targetEntityType: 'OFFBOARDING_WORKFLOW',
                targetEntityId: 'off-1',
                workflowType: 'OFFBOARDING',
                workflowId: 'off-1',
                status: 'PENDING',
                requestedBy: 'u1',
                approvingUserId: null,
                reason: 'Deactivate EMP-105 accounts',
                decisionNotes: null,
                payloadJson: null,
                executionResultJson: null,
                requestedAt: new Date().toISOString(),
                decidedAt: null,
                expiresAt: null,
                version: 0,
              },
            ],
            error: null,
            timestamp: '',
          }),
          { status: 200 }
        );
      }
      if (url.endsWith('/ai/chat') && init?.method === 'POST') {
        const userMsg = {
          id: 'm1',
          senderRole: 'USER',
          content: 'Start the offboarding workflow for employee EMP-105.',
          executionId: null,
          createdAt: new Date().toISOString(),
        };
        const assistantMsg = {
          id: 'm2',
          senderRole: 'ASSISTANT',
          content: 'Initiated offboarding for Rahul Sharma (EMP-105). Account deactivation is awaiting human approval.',
          executionId: 'exec-99',
          createdAt: new Date().toISOString(),
        };
        messages.push(userMsg, assistantMsg);
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              session: { id: 'sess-1', title: 'Offboard EMP-105', lastMessageAt: new Date().toISOString() },
              userMessage: userMsg,
              assistantMessage: assistantMsg,
              execution: {
                id: 'exec-99',
                agentName: 'HR_SUPERVISOR_AGENT',
                initiatedByUserId: 'u1',
                originalRequest: userMsg.content,
                executionPlanJson: JSON.stringify({ steps: ['OFFBOARDING_AGENT', 'IT_OPERATIONS_AGENT'] }),
                currentStep: 'AWAITING_HUMAN_APPROVAL',
                status: 'AWAITING_APPROVAL',
                approvalId: null,
                summary: assistantMsg.content,
                errorMessage: null,
                startedAt: new Date().toISOString(),
                completedAt: null,
                version: 0,
              },
              toolCalls: [
                {
                  id: 'tc-1',
                  executionId: 'exec-99',
                  agentName: 'OFFBOARDING_AGENT',
                  mcpServer: 'it-operations-mcp',
                  toolName: 'request_account_deactivation',
                  argumentsRedactedJson: '{}',
                  resultSummaryJson: '{}',
                  status: 'BLOCKED_BY_APPROVAL',
                  idempotencyKey: 'k1',
                  durationMs: 3,
                  calledAt: new Date().toISOString(),
                },
              ],
            },
            error: null,
            timestamp: '',
          }),
          { status: 200 }
        );
      }
      return new Response('{}', { status: 404 });
    });

    const user = userEvent.setup();
    renderCopilot();

    await user.click(screen.getByRole('button', { name: /Start the offboarding workflow for employee EMP-105/i }));

    await waitFor(() => {
      expect(screen.getByText('request_account_deactivation')).toBeInTheDocument();
      expect(screen.getByText('Account Deactivation')).toBeInTheDocument();
      expect(screen.getByText('Awaiting Approval')).toBeInTheDocument();
    });
  });
});
