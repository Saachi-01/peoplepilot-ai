import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from '@/store/AuthContext';
import AppRoutes from '@/App';

function renderApp(initialPath = '/login') {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <AuthProvider>
        <MemoryRouter initialEntries={[initialPath]}>
          <AppRoutes />
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

describe('Authentication Flow', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('redirects unauthenticated users to login and logs in successfully', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/auth/login')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              accessToken: 'test-access-token',
              refreshToken: 'test-refresh-token',
              tokenType: 'Bearer',
              expiresInMs: 900000,
              user: {
                id: 'u1',
                organizationId: 'o1',
                organizationName: 'Acme Corp [DEMO]',
                organizationSlug: 'acme-demo',
                email: 'hr.admin@acme-demo.peoplepilot.ai',
                fullName: 'Priya Nair',
                roles: ['HR_ADMIN'],
              },
            },
            error: null,
            timestamp: new Date().toISOString(),
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }

      if (url.endsWith('/dashboard/summary')) {
        return new Response(
          JSON.stringify({
            success: true,
            data: {
              totalEmployees: 7,
              totalDepartments: 4,
              activeOnboarding: 2,
              activeOffboarding: 0,
              pendingApprovals: 0,
              overdueTasks: 0,
              agentExecutionsToday: 0,
              headcountByDepartment: [{ department: 'Engineering', count: 3 }],
              lifecycleBreakdown: [{ status: 'ACTIVE', count: 5 }],
              recentEmployees: [],
            },
            error: null,
            timestamp: new Date().toISOString(),
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }

      return new Response('{}', { status: 404 });
    });

    const user = userEvent.setup();
    renderApp('/dashboard');

    expect(screen.getByRole('heading', { name: 'PeoplePilot AI' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Fill HR Admin' }));
    await user.click(screen.getByRole('button', { name: 'Sign In' }));

    await waitFor(
      () => {
        expect(screen.getByRole('heading', { name: 'HR Command Center' })).toBeInTheDocument();
      },
      { timeout: 5000 }
    );

    expect(fetchMock).toHaveBeenCalled();
  });

  it('displays server error on invalid credentials', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          success: false,
          data: null,
          error: { code: 'UNAUTHORIZED', message: 'Invalid email or password' },
          timestamp: new Date().toISOString(),
        }),
        { status: 401, headers: { 'Content-Type': 'application/json' } }
      )
    );

    const user = userEvent.setup();
    renderApp('/login');

    await user.type(screen.getByLabelText(/Email Address/i), 'bad@acme.io');
    await user.type(screen.getByLabelText(/Password/i), 'WrongPassword');
    await user.click(screen.getByRole('button', { name: 'Sign In' }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Invalid email or password');
    });
  });
});
