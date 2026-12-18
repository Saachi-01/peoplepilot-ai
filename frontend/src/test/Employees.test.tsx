import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from '@/store/AuthContext';
import { Employees } from '@/pages/Employees';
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

function renderEmployees() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <AuthProvider>
        <MemoryRouter>
          <Employees />
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

describe('Employees Page', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('renders employees and allows HR_ADMIN to create a new employee', async () => {
    seedAuth(['HR_ADMIN']);

    const employees = [
      {
        id: 'e1',
        employeeCode: 'EMP-100',
        fullName: 'Rohan Kulkarni',
        email: 'rohan@acme.io',
        phone: null,
        departmentId: 'd1',
        departmentName: 'Engineering',
        designation: 'Engineering Manager',
        reportingManagerId: null,
        reportingManagerName: null,
        joiningDate: '2025-01-10',
        employmentType: 'FULL_TIME',
        location: 'Bengaluru',
        lifecycleStatus: 'ACTIVE',
        version: 0,
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString(),
      },
    ];

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      if (url.includes('/departments')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: [
              {
                id: 'd1',
                name: 'Engineering',
                code: 'ENG',
                description: null,
                headUserId: null,
                headUserName: null,
                employeeCount: 1,
                createdAt: new Date().toISOString(),
              },
            ],
            error: null,
            timestamp: new Date().toISOString(),
          }),
          { status: 200 }
        );
      }

      if (url.includes('/employees') && (!init?.method || init.method === 'GET')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: { items: employees, page: 0, size: 50, totalElements: employees.length, totalPages: 1 },
            error: null,
            timestamp: new Date().toISOString(),
          }),
          { status: 200 }
        );
      }

      if (url.includes('/employees') && init?.method === 'POST') {
        const body = JSON.parse(String(init.body));
        const created = {
          id: 'e2',
          ...body,
          departmentName: 'Engineering',
          reportingManagerName: null,
          lifecycleStatus: 'PRE_ONBOARDING',
          version: 0,
          createdAt: new Date().toISOString(),
          updatedAt: new Date().toISOString(),
        };
        employees.push(created);
        return new Response(
          JSON.stringify({ success: true, data: created, error: null, timestamp: new Date().toISOString() }),
          { status: 201 }
        );
      }

      if (url.includes('/employees') && init?.method === 'PUT') {
        const body = JSON.parse(String(init.body));
        const updated = {
          ...employees[0],
          ...body,
          version: body.version + 1,
          updatedAt: new Date().toISOString(),
        };
        employees[0] = updated;
        return new Response(
          JSON.stringify({ success: true, data: updated, error: null, timestamp: new Date().toISOString() }),
          { status: 200 }
        );
      }

      return new Response('{}', { status: 404 });
    });

    const user = userEvent.setup();
    renderEmployees();

    await waitFor(() => {
      expect(screen.getByText('Rohan Kulkarni')).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: /Add Employee/i }));
    await user.type(screen.getByLabelText(/Employee ID/i), 'EMP-200');
    await user.type(screen.getByLabelText(/Full Name/i), 'Rahul Sharma');
    await user.type(screen.getByLabelText(/Work Email/i), 'rahul@acme.io');
    await user.type(screen.getByLabelText(/Designation/i), 'Backend Developer');
    await user.click(screen.getByRole('button', { name: /Create Employee/i }));

    await waitFor(() => {
      expect(screen.getByText('Rahul Sharma')).toBeInTheDocument();
    });

    // Edit existing employee and verify version is sent for optimistic locking
    const editButtons = screen.getAllByRole('button', { name: /Edit/i });
    await user.click(editButtons[0]);
    const designationInput = screen.getByLabelText(/Designation/i);
    await user.clear(designationInput);
    await user.type(designationInput, 'VP Engineering');
    await user.click(screen.getByRole('button', { name: /Save Changes/i }));

    await waitFor(() => {
      expect(screen.getByText('VP Engineering')).toBeInTheDocument();
    });
    expect(employees[0].version).toBe(1);
  });

  it('hides HR management buttons when signed in as EMPLOYEE', async () => {
    seedAuth(['EMPLOYEE']);

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.includes('/departments')) {
        return new Response(JSON.stringify({ success: true, data: [], error: null, timestamp: '' }), { status: 200 });
      }
      return new Response(
        JSON.stringify({
          success: true,
          data: { items: [], page: 0, size: 50, totalElements: 0, totalPages: 0 },
          error: null,
          timestamp: '',
        }),
        { status: 200 }
      );
    });

    renderEmployees();

    await waitFor(() => {
      expect(screen.getByText(/No employees match/i)).toBeInTheDocument();
    });

    expect(screen.queryByRole('button', { name: /Add Employee/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Add Department/i })).not.toBeInTheDocument();
  });
});
