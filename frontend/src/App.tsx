import React, { Suspense, lazy } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { useAuth } from '@/store/AuthContext';
import { SidebarLayout } from '@/components/layout/SidebarLayout';
import { Login } from '@/pages/Login';

const Dashboard = lazy(() => import('@/pages/Dashboard').then((m) => ({ default: m.Dashboard })));
const Employees = lazy(() => import('@/pages/Employees').then((m) => ({ default: m.Employees })));
const Onboarding = lazy(() => import('@/pages/Onboarding').then((m) => ({ default: m.Onboarding })));
const Offboarding = lazy(() => import('@/pages/Offboarding').then((m) => ({ default: m.Offboarding })));
const Documents = lazy(() => import('@/pages/Documents').then((m) => ({ default: m.Documents })));
const Tasks = lazy(() => import('@/pages/Tasks').then((m) => ({ default: m.Tasks })));
const Approvals = lazy(() => import('@/pages/Approvals').then((m) => ({ default: m.Approvals })));
const AICopilot = lazy(() => import('@/pages/AICopilot').then((m) => ({ default: m.AICopilot })));
const AgentMonitor = lazy(() => import('@/pages/AgentMonitor').then((m) => ({ default: m.AgentMonitor })));
const Reports = lazy(() => import('@/pages/Reports').then((m) => ({ default: m.Reports })));
const Settings = lazy(() => import('@/pages/Settings').then((m) => ({ default: m.Settings })));

function RequireAuth({ children }: { children: React.ReactNode }) {
  const { isAuthenticated } = useAuth();
  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }
  return <>{children}</>;
}

function PageLoader() {
  return <div className="py-12 text-center text-sm text-slate-400">Loading workspace module...</div>;
}

export function AppRoutes() {
  const { isAuthenticated } = useAuth();

  return (
    <Suspense fallback={<PageLoader />}>
      <Routes>
        <Route
          path="/login"
          element={isAuthenticated ? <Navigate to="/dashboard" replace /> : <Login />}
        />

        <Route
          path="/"
          element={
            <RequireAuth>
              <SidebarLayout />
            </RequireAuth>
          }
        >
          <Route index element={<Navigate to="/dashboard" replace />} />
          <Route path="dashboard" element={<Dashboard />} />
          <Route path="employees" element={<Employees />} />
          <Route path="onboarding" element={<Onboarding />} />
          <Route path="offboarding" element={<Offboarding />} />
          <Route path="documents" element={<Documents />} />
          <Route path="tasks" element={<Tasks />} />
          <Route path="approvals" element={<Approvals />} />
          <Route path="ai-copilot" element={<AICopilot />} />
          <Route path="agent-monitor" element={<AgentMonitor />} />
          <Route path="reports" element={<Reports />} />
          <Route path="settings" element={<Settings />} />
        </Route>

        <Route path="*" element={<Navigate to="/dashboard" replace />} />
      </Routes>
    </Suspense>
  );
}

export default AppRoutes;
