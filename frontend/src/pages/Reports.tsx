import { useQuery } from '@tanstack/react-query';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { useAuth } from '@/store/AuthContext';
import { dashboardService } from '@/services/dashboardService';
import { humanizeLabel } from '@/utils/format';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';

export function Reports() {
  const { hasAnyRole } = useAuth();
  const allowed = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER']);

  const onboardingQuery = useQuery({
    queryKey: ['analytics-onboarding'],
    queryFn: dashboardService.getOnboardingAnalytics,
    enabled: allowed,
  });

  const offboardingQuery = useQuery({
    queryKey: ['analytics-offboarding'],
    queryFn: dashboardService.getOffboardingAnalytics,
    enabled: allowed,
  });

  const agentQuery = useQuery({
    queryKey: ['analytics-agents'],
    queryFn: dashboardService.getAgentActivity,
    enabled: allowed,
  });

  if (!allowed) {
    return (
      <Card>
        <CardContent className="py-10 text-center text-sm text-slate-500">
          Analytics reports are restricted to HR, IT, and Manager roles.
        </CardContent>
      </Card>
    );
  }

  const onboarding = onboardingQuery.data;
  const offboarding = offboardingQuery.data;
  const agents = agentQuery.data;

  const onboardingChart = (onboarding?.byStatus ?? []).map((item) => ({
    ...item,
    label: humanizeLabel(item.status),
  }));

  const agentChart = (agents?.byStatus ?? []).map((item) => ({
    ...item,
    label: humanizeLabel(item.status),
  }));

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">HR Analytics & Reports</h1>
        <p className="text-sm text-slate-500">
          Onboarding velocity, offboarding clearance completion, and AI orchestration volume.
        </p>
      </div>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <Card>
          <CardContent className="p-5">
            <div className="text-xs font-medium text-slate-500">Onboarding Workflows</div>
            <div className="mt-1 text-2xl font-bold text-slate-900">{onboarding?.total ?? 0}</div>
            <div className="mt-1 text-xs text-blue-600">
              Avg Progress: {onboarding?.averageProgressPercent ?? 0}%
            </div>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="p-5">
            <div className="text-xs font-medium text-slate-500">Offboarding Workflows</div>
            <div className="mt-1 text-2xl font-bold text-slate-900">{offboarding?.total ?? 0}</div>
            <div className="mt-2 flex flex-wrap gap-1">
              <Badge tone="neutral">Manager: {offboarding?.managerClearedCount ?? 0}</Badge>
              <Badge tone="neutral">IT: {offboarding?.itClearedCount ?? 0}</Badge>
              <Badge tone="neutral">HR: {offboarding?.hrClearedCount ?? 0}</Badge>
            </div>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="p-5">
            <div className="text-xs font-medium text-slate-500">Total AI Executions</div>
            <div className="mt-1 text-2xl font-bold text-slate-900">{agents?.totalExecutions ?? 0}</div>
            <div className="mt-1 text-xs text-violet-600">Across {agents?.agents.length ?? 0} specialized agents</div>
          </CardContent>
        </Card>
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Onboarding Status Distribution</CardTitle>
          </CardHeader>
          <CardContent className="h-64">
            {onboardingChart.length === 0 ? (
              <div className="flex h-full items-center justify-center text-sm text-slate-400">
                No onboarding workflows recorded yet.
              </div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={onboardingChart}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="label" tick={{ fontSize: 11, fill: '#475569' }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#475569' }} />
                  <Tooltip />
                  <Bar dataKey="count" fill="#2563EB" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>AI Execution Outcomes</CardTitle>
          </CardHeader>
          <CardContent className="h-64">
            {agentChart.length === 0 ? (
              <div className="flex h-full items-center justify-center text-sm text-slate-400">
                No AI executions recorded yet.
              </div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={agentChart}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="label" tick={{ fontSize: 11, fill: '#475569' }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#475569' }} />
                  <Tooltip />
                  <Bar dataKey="count" fill="#7C3AED" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            )}
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
