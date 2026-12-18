import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from '@/store/AuthContext';
import { Onboarding } from '@/pages/Onboarding';
import { Approvals } from '@/pages/Approvals';
import type { RoleName } from '@/types/api';

function seedAuth(roles: RoleName[]) {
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
        email: 'user@acme.io',
        fullName: 'Test User',
        roles,
      },
    })
  );
}

function renderWithProviders(ui: React.ReactElement) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <AuthProvider>
        <MemoryRouter>{ui}</MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

describe('Phase 2 Workflows & Approvals UI', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('starts a DRAFT onboarding workflow for HR_ADMIN', async () => {
    seedAuth(['HR_ADMIN']);

    const workflows = [
      {
        id: 'wf-1',
        employeeId: 'emp-1',
        employeeCode: 'EMP-105',
        employeeName: 'Rahul Sharma',
        departmentName: 'Engineering',
        designation: 'Backend Developer',
        status: 'DRAFT',
        targetJoiningDate: '2026-12-30',
        progressPercent: 0,
        startedAt: null,
        completedAt: null,
        version: 0,
        createdAt: new Date().toISOString(),
      },
    ];

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      if (url.includes('/employees')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: { items: [], page: 0, size: 100, totalElements: 0, totalPages: 0 },
            error: null,
            timestamp: '',
          }),
          { status: 200 }
        );
      }
      if (url.endsWith('/onboarding') && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify({ success: true, data: workflows, error: null, timestamp: '' }), {
          status: 200,
        });
      }
      if (url.endsWith('/onboarding/wf-1/start') && init?.method === 'POST') {
        workflows[0] = { ...workflows[0], status: 'IN_PROGRESS', version: 1 };
        return new Response(JSON.stringify({ success: true, data: workflows[0], error: null, timestamp: '' }), {
          status: 200,
        });
      }
      return new Response('{}', { status: 404 });
    });

    const user = userEvent.setup();
    renderWithProviders(<Onboarding />);

    await waitFor(() => {
      expect(screen.getByText('Rahul Sharma')).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: /Start Onboarding/i }));

    await waitFor(() => {
      expect(screen.getAllByText('In Progress').length).toBeGreaterThan(0);
    });
  });

  it('allows IT_ADMIN to approve pending deactivation and blocks EMPLOYEE from Approvals view', async () => {
    seedAuth(['IT_ADMIN']);

    const approvals = [
      {
        id: 'app-1',
        actionType: 'OFFBOARDING_ACCOUNT_DEACTIVATION',
        targetEntityType: 'OFFBOARDING_WORKFLOW',
        targetEntityId: '11111111-1111-1111-1111-111111111111',
        workflowType: 'OFFBOARDING',
        workflowId: '11111111-1111-1111-1111-111111111111',
        status: 'PENDING',
        requestedBy: 'u-hr',
        approvingUserId: null,
        reason: 'Account deactivation request for EMP-102',
        decisionNotes: null,
        payloadJson: null,
        executionResultJson: null,
        requestedAt: new Date().toISOString(),
        decidedAt: null,
        expiresAt: null,
        version: 0,
      },
    ];

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      if (url.includes('/approvals') && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify({ success: true, data: approvals, error: null, timestamp: '' }), {
          status: 200,
        });
      }
      if (url.endsWith('/approvals/app-1/approve') && init?.method === 'POST') {
        approvals[0] = { ...approvals[0], status: 'APPROVED', version: 1 };
        return new Response(JSON.stringify({ success: true, data: approvals[0], error: null, timestamp: '' }), {
          status: 200,
        });
      }
      return new Response('{}', { status: 404 });
    });

    const user = userEvent.setup();
    const { unmount } = renderWithProviders(<Approvals />);

    await waitFor(() => {
      expect(screen.getByText('Account Deactivation')).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: /Approve/i }));

    await waitFor(() => {
      expect(screen.getByText('Approved', { selector: 'span' })).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: /Approve/i })).not.toBeInTheDocument();
    });
    unmount();

    // EMPLOYEE role cannot access Approvals queue
    seedAuth(['EMPLOYEE']);
    renderWithProviders(<Approvals />);
    expect(screen.getByText(/Approvals are restricted to HR, IT, and Manager roles/i)).toBeInTheDocument();
  });
});
