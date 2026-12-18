import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from '@/store/AuthContext';
import { AgentMonitor } from '@/pages/AgentMonitor';

describe('AgentMonitor Page', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.setItem(
      'peoplepilot_auth',
      JSON.stringify({
        accessToken: 'jwt',
        refreshToken: 'ref',
        tokenType: 'Bearer',
        expiresInMs: 900000,
        user: {
          id: 'u1',
          organizationId: 'org1',
          organizationName: 'Acme',
          organizationSlug: 'acme-demo',
          email: 'hr@acme.io',
          fullName: 'Priya',
          roles: ['HR_ADMIN'],
        },
      })
    );
  });

  it('displays registered agents, execution timeline, and tool history', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/ai/agents')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: [
              {
                name: 'HR_SUPERVISOR_AGENT',
                role: 'Orchestrator',
                capabilities: ['Intent routing'],
                successfulExecutions: 4,
                failedExecutions: 1,
              },
            ],
            error: null,
            timestamp: '',
          }),
          { status: 200 }
        );
      }
      if (url.endsWith('/ai/executions')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: [
              {
                id: 'exec-1',
                agentName: 'HR_SUPERVISOR_AGENT',
                initiatedByUserId: 'u1',
                originalRequest: 'Onboard Rahul Sharma',
                executionPlanJson: null,
                currentStep: 'COMPLETED',
                status: 'COMPLETED',
                approvalId: null,
                summary: 'Onboarded Rahul Sharma.',
                errorMessage: null,
                startedAt: new Date().toISOString(),
                completedAt: new Date().toISOString(),
                version: 1,
              },
            ],
            error: null,
            timestamp: '',
          }),
          { status: 200 }
        );
      }
      return new Response('{}', { status: 404 });
    });

    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={qc}>
        <AuthProvider>
          <MemoryRouter>
            <AgentMonitor />
          </MemoryRouter>
        </AuthProvider>
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('4 OK')).toBeInTheDocument();
      expect(screen.getByText('Onboarded Rahul Sharma.')).toBeInTheDocument();
    });
  });
});
