import { useQuery } from '@tanstack/react-query';
import {
  Activity,
  AlertTriangle,
  ArrowRight,
  Building2,
  Clock,
  ShieldAlert,
  Sparkles,
  UserMinus,
  UserPlus,
  Users,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Link } from 'react-router-dom';
import { useAuth } from '@/store/AuthContext';
import { dashboardService } from '@/services/dashboardService';
import { formatShortDateTime, humanizeLabel } from '@/utils/format';
import { Avatar } from '@/components/ui/Avatar';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';

function lifecycleBadgeTone(status: string) {
  switch (status) {
    case 'ACTIVE':
      return 'emerald';
    case 'ONBOARDING':
    case 'PRE_ONBOARDING':
      return 'blue';
    case 'OFFBOARDING':
      return 'amber';
    default:
      return 'neutral';
  }
}

function lifecycleBarColor(status: string) {
  switch (status) {
    case 'ACTIVE':
      return 'bg-emerald-500';
    case 'ONBOARDING':
    case 'PRE_ONBOARDING':
      return 'bg-blue-500';
    case 'OFFBOARDING':
      return 'bg-amber-500';
    default:
      return 'bg-slate-400';
  }
}

export function Dashboard() {
  const { hasAnyRole, user } = useAuth();
  const canViewDashboardSummary = hasAnyRole([
    'SUPER_ADMIN',
    'HR_ADMIN',
    'HR_MANAGER',
    'IT_ADMIN',
    'MANAGER',
  ]);

  const { data, isLoading, error } = useQuery({
    queryKey: ['dashboard-summary'],
    queryFn: dashboardService.getSummary,
    enabled: canViewDashboardSummary,
  });

  const insightsQuery = useQuery({
    queryKey: ['dashboard-insights'],
    queryFn: dashboardService.getInsights,
    enabled: canViewDashboardSummary,
  });

  if (!canViewDashboardSummary) {
    return (
      <div className="space-y-6">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Welcome, {user?.fullName}
          </h1>
          <p className="text-sm text-slate-500">
            Employee self-service workspace for {user?.organizationName}.
          </p>
        </div>
        <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
          <Card>
            <CardContent className="p-5 space-y-3">
              <h2 className="text-sm font-semibold text-slate-900">My Profile & Status</h2>
              <p className="text-xs text-slate-500">View your employment details, manager, and joining milestones.</p>
              <Link to="/employees" className="inline-flex items-center gap-1 text-xs font-semibold text-blue-600 hover:underline">
                View Profile <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </CardContent>
          </Card>
          <Card>
            <CardContent className="p-5 space-y-3">
              <h2 className="text-sm font-semibold text-slate-900">Documents & Tasks</h2>
              <p className="text-xs text-slate-500">Upload required onboarding documents and check assigned tasks.</p>
              <Link to="/documents" className="inline-flex items-center gap-1 text-xs font-semibold text-blue-600 hover:underline">
                Open Documents <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </CardContent>
          </Card>
          <Card>
            <CardContent className="p-5 space-y-3">
              <h2 className="text-sm font-semibold text-slate-900">HR Assistant</h2>
              <p className="text-xs text-slate-500">Ask company leave, holiday, or onboarding policy questions anytime.</p>
              <Link to="/ai-copilot" className="inline-flex items-center gap-1 text-xs font-semibold text-violet-600 hover:underline">
                Ask AI Copilot <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </CardContent>
          </Card>
        </div>
      </div>
    );
  }

  if (isLoading) {
    return (
      <div className="space-y-6">
        <h1 className="text-2xl font-bold text-slate-900">HR Command Center</h1>
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {Array.from({ length: 6 }).map((_, i) => (
            <div key={i} className="h-28 animate-pulse rounded-xl bg-white border border-slate-200" />
          ))}
        </div>
      </div>
    );
  }

  if (error || !data) {
    return (
      <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-700">
        Failed to load dashboard metrics. Ensure the backend API is running.
      </div>
    );
  }

  const metrics = [
    {
      label: 'Total Employees',
      value: data.totalEmployees,
      hint: 'View directory',
      to: '/employees',
      icon: Users,
      accent: 'text-blue-600 bg-blue-50',
    },
    {
      label: 'Active Onboarding',
      value: data.activeOnboarding,
      hint: 'Manage new hires',
      to: '/onboarding',
      icon: UserPlus,
      accent: 'text-violet-600 bg-violet-50',
    },
    {
      label: 'Active Offboarding',
      value: data.activeOffboarding,
      hint: 'Track clearances',
      to: '/offboarding',
      icon: UserMinus,
      accent: 'text-amber-600 bg-amber-50',
    },
    {
      label: 'Pending Approvals',
      value: data.pendingApprovals,
      hint: data.pendingApprovals > 0 ? 'Needs sign-off' : 'All caught up',
      to: '/approvals',
      icon: ShieldAlert,
      accent: 'text-rose-600 bg-rose-50',
    },
    {
      label: 'Overdue Tasks',
      value: data.overdueTasks,
      hint: data.overdueTasks > 0 ? 'Follow up due items' : 'On track',
      to: '/tasks',
      icon: AlertTriangle,
      accent: 'text-orange-600 bg-orange-50',
    },
    {
      label: 'Departments',
      value: data.totalDepartments,
      hint: 'Browse teams',
      to: '/employees',
      icon: Building2,
      accent: 'text-emerald-600 bg-emerald-50',
    },
  ];

  const totalForBars = Math.max(
    1,
    data.lifecycleBreakdown.reduce((sum, item) => sum + item.count, 0)
  );
  const insights = insightsQuery.data;

  const formatAuditText = (detailsJson: string, fallbackAction: string) => {
    try {
      const parsed = JSON.parse(detailsJson) as { summary?: string; title?: string };
      if (parsed.summary) return parsed.summary;
      if (parsed.title) return `${humanizeLabel(fallbackAction)}: ${parsed.title}`;
    } catch {
      // Ignore malformed JSON
    }
    return humanizeLabel(fallbackAction);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">HR Command Center</h1>
          <p className="text-sm text-slate-500">
            Workforce overview, active workflows, and items waiting for review.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {insights && (
            <div className="inline-flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs text-slate-600">
              Avg Onboarding: <strong className="text-slate-900">{insights.averageOnboardingProgress}%</strong>
              <span className="text-slate-300">|</span>
              Completed: <strong className="text-emerald-700">{insights.completedOnboardingCount}</strong>
            </div>
          )}
          <Link
            to="/agent-monitor"
            className="inline-flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs text-slate-600 hover:bg-slate-50"
          >
            <Activity className="h-3.5 w-3.5 text-blue-600" />
            AI Runs Today: <strong className="text-slate-900">{data.agentExecutionsToday}</strong>
          </Link>
          <Link
            to="/ai-copilot"
            className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-blue-700"
          >
            <Sparkles className="h-3.5 w-3.5" />
            Run HR Workflow
          </Link>
        </div>
      </div>

      {data.totalEmployees === 0 && (
        <Card className="border-blue-200 bg-gradient-to-r from-blue-50/70 to-violet-50/60">
          <CardContent className="flex flex-col gap-4 p-5 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="text-base font-semibold text-slate-900">Set up your workspace</h2>
              <p className="mt-1 text-sm text-slate-600">
                Your new organization starts clean. Add your first department and employee, or ask AI Copilot to scaffold onboarding.
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <Link
                to="/employees"
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-700"
              >
                Add First Employee
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </div>
          </CardContent>
        </Card>
      )}

      {(data.pendingApprovals > 0 || data.overdueTasks > 0) && (
        <div className="flex flex-col gap-3 rounded-2xl border border-amber-200/80 bg-amber-50/70 p-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-start gap-3">
            <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
            <div>
              <div className="text-sm font-semibold text-slate-900">Needs Attention Today</div>
              <p className="text-xs text-slate-600">
                {data.pendingApprovals > 0 && `${data.pendingApprovals} approval request${data.pendingApprovals > 1 ? 's' : ''} awaiting decision`}
                {data.pendingApprovals > 0 && data.overdueTasks > 0 && ' · '}
                {data.overdueTasks > 0 && `${data.overdueTasks} overdue workflow task${data.overdueTasks > 1 ? 's' : ''}`}
              </p>
            </div>
          </div>
          <div className="flex flex-wrap gap-2">
            {data.pendingApprovals > 0 && (
              <Link
                to="/approvals"
                className="inline-flex items-center gap-1 rounded-lg bg-white px-3 py-1.5 text-xs font-semibold text-slate-900 border border-amber-200 hover:bg-amber-100/50"
              >
                Review Approvals <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            )}
            {data.overdueTasks > 0 && (
              <Link
                to="/tasks"
                className="inline-flex items-center gap-1 rounded-lg bg-white px-3 py-1.5 text-xs font-semibold text-slate-900 border border-amber-200 hover:bg-amber-100/50"
              >
                Open Tasks <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            )}
          </div>
        </div>
      )}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3">
        {metrics.map((m) => {
          const Icon = m.icon;
          return (
            <Link key={m.label} to={m.to} className="group block">
              <Card className="transition-all group-hover:border-blue-300 group-hover:shadow-md">
                <CardContent className="flex items-center justify-between p-5">
                  <div>
                    <p className="text-xs font-medium text-slate-500">{m.label}</p>
                    <p className="mt-1 text-2xl font-bold text-slate-900">{m.value}</p>
                    <p className="mt-1 inline-flex items-center gap-1 text-[11px] font-medium text-slate-500 group-hover:text-blue-600">
                      {m.hint}
                      <ArrowRight className="h-3 w-3 opacity-0 transition-opacity group-hover:opacity-100" />
                    </p>
                  </div>
                  <div className={`flex h-11 w-11 items-center justify-center rounded-xl ${m.accent}`}>
                    <Icon className="h-5 w-5" />
                  </div>
                </CardContent>
              </Card>
            </Link>
          );
        })}
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <Card className="lg:col-span-2">
          <CardHeader>
            <CardTitle>Headcount by Department</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="h-64 w-full">
              {data.headcountByDepartment.length === 0 ? (
                <div className="flex h-full items-center justify-center text-sm text-slate-400">
                  No department headcount records yet.
                </div>
              ) : (
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={data.headcountByDepartment}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                    <XAxis dataKey="department" tick={{ fontSize: 12, fill: '#475569' }} />
                    <YAxis allowDecimals={false} tick={{ fontSize: 12, fill: '#475569' }} />
                    <Tooltip />
                    <Bar dataKey="count" fill="#2563EB" radius={[6, 6, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              )}
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Team Lifecycle Breakdown</CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            {data.lifecycleBreakdown.length === 0 ? (
              <p className="text-sm text-slate-400">No employee records found.</p>
            ) : (
              data.lifecycleBreakdown.map((item) => {
                const pct = Math.round((item.count / totalForBars) * 100);
                return (
                  <div key={item.status} className="space-y-1.5">
                    <div className="flex items-center justify-between text-xs">
                      <span className="font-medium text-slate-700">{humanizeLabel(item.status)}</span>
                      <span className="font-semibold text-slate-900">
                        {item.count} <span className="font-normal text-slate-400">({pct}%)</span>
                      </span>
                    </div>
                    <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
                      <div
                        className={`h-full rounded-full ${lifecycleBarColor(item.status)}`}
                        style={{ width: `${Math.max(8, pct)}%` }}
                      />
                    </div>
                  </div>
                );
              })
            )}
          </CardContent>
        </Card>
      </div>

      {insights && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
          <Card>
            <CardHeader>
              <CardTitle>6-Month Hiring Trends</CardTitle>
            </CardHeader>
            <CardContent className="h-56">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={insights.monthlyHiringTrends}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="month" tick={{ fontSize: 11, fill: '#475569' }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#475569' }} />
                  <Tooltip />
                  <Bar dataKey="hires" fill="#7C3AED" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Pending vs Completed Tasks</CardTitle>
            </CardHeader>
            <CardContent className="h-56">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={insights.taskStats}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                  <XAxis dataKey="label" tick={{ fontSize: 11, fill: '#475569' }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#475569' }} />
                  <Tooltip />
                  <Bar dataKey="count" fill="#0EA5E9" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="flex flex-row items-center justify-between">
              <CardTitle>Recent Activity Feed</CardTitle>
              <span className="text-[11px] font-medium text-emerald-700">
                Agent Success: {insights.agentSuccessRatePercent}%
              </span>
            </CardHeader>
            <CardContent className="space-y-3 max-h-56 overflow-y-auto">
              {insights.recentActivities.length === 0 ? (
                <p className="text-xs text-slate-400">No recent workflow activity logged yet.</p>
              ) : (
                insights.recentActivities.map((act) => (
                  <div key={act.id} className="flex items-start gap-2.5 text-xs">
                    <Clock className="mt-0.5 h-3.5 w-3.5 shrink-0 text-blue-600" />
                    <div className="min-w-0 flex-1">
                      <div className="text-slate-800">{formatAuditText(act.detailsJson, act.action)}</div>
                      <div className="text-[10px] text-slate-400">
                        {humanizeLabel(act.entityType)} · {formatShortDateTime(act.createdAt)}
                      </div>
                    </div>
                  </div>
                ))
              )}
            </CardContent>
          </Card>
        </div>
      )}

      <Card>
        <CardHeader className="flex flex-row items-center justify-between">
          <CardTitle>Recent Employee Activity</CardTitle>
          <Link to="/employees" className="text-xs font-semibold text-blue-600 hover:underline">
            View all employees →
          </Link>
        </CardHeader>
        <CardContent className="p-0">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="border-b border-slate-100 bg-slate-50/70 text-xs text-slate-500">
                <tr>
                  <th scope="col" className="px-6 py-3 font-medium">Employee</th>
                  <th scope="col" className="px-6 py-3 font-medium">Role</th>
                  <th scope="col" className="px-6 py-3 font-medium">Department</th>
                  <th scope="col" className="px-6 py-3 font-medium">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data.recentEmployees.length === 0 ? (
                  <tr>
                    <td colSpan={4} className="px-6 py-8 text-center text-slate-400">
                      No recent employee records yet.
                    </td>
                  </tr>
                ) : (
                  data.recentEmployees.map((emp) => (
                    <tr key={emp.id} className="hover:bg-slate-50/60">
                      <td className="px-6 py-3">
                        <div className="flex items-center gap-3">
                          <Avatar name={emp.fullName} size="sm" />
                          <div>
                            <div className="font-medium text-slate-900">{emp.fullName}</div>
                            <div className="font-mono text-[11px] text-slate-400">{emp.employeeCode}</div>
                          </div>
                        </div>
                      </td>
                      <td className="px-6 py-3 text-slate-600">{emp.designation}</td>
                      <td className="px-6 py-3 text-slate-600">{emp.departmentName}</td>
                      <td className="px-6 py-3">
                        <Badge tone={lifecycleBadgeTone(emp.lifecycleStatus)}>
                          {humanizeLabel(emp.lifecycleStatus)}
                        </Badge>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </CardContent>
      </Card>
    </div>
  );
}
