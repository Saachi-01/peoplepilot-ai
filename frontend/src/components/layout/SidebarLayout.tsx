import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import {
  Activity,
  BarChart3,
  Bell,
  Bot,
  CheckSquare,
  FileText,
  LayoutDashboard,
  LogOut,
  Menu,
  Settings,
  ShieldCheck,
  Sparkles,
  UserMinus,
  UserPlus,
  Users,
  X,
} from 'lucide-react';
import { useAuth } from '@/store/AuthContext';
import { dashboardService } from '@/services/dashboardService';
import { notificationsApi } from '@/services/workflowService';
import { cn } from '@/utils/cn';
import { formatShortDateTime, humanizeLabel } from '@/utils/format';
import { Avatar } from '@/components/ui/Avatar';
import { Badge } from '@/components/ui/Badge';

interface NavSection {
  title: string;
  items: Array<{
    to: string;
    label: string;
    icon: typeof LayoutDashboard;
    badgeKey?: 'approvals' | 'tasks';
  }>;
}

const NAV_SECTIONS: NavSection[] = [
  {
    title: 'Overview',
    items: [
      { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard },
      { to: '/reports', label: 'Reports', icon: BarChart3 },
    ],
  },
  {
    title: 'People & Workflows',
    items: [
      { to: '/employees', label: 'Employees', icon: Users },
      { to: '/onboarding', label: 'Onboarding', icon: UserPlus },
      { to: '/offboarding', label: 'Offboarding', icon: UserMinus },
      { to: '/documents', label: 'Documents', icon: FileText },
      { to: '/tasks', label: 'Tasks', icon: CheckSquare, badgeKey: 'tasks' },
      { to: '/approvals', label: 'Approvals', icon: ShieldCheck, badgeKey: 'approvals' },
    ],
  },
  {
    title: 'AI Automation',
    items: [
      { to: '/ai-copilot', label: 'AI Copilot', icon: Bot },
      { to: '/agent-monitor', label: 'Agent Monitor', icon: Activity },
    ],
  },
  {
    title: 'Administration',
    items: [{ to: '/settings', label: 'Settings', icon: Settings }],
  },
];

export function SidebarLayout() {
  const { user, logout, hasAnyRole } = useAuth();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [notifOpen, setNotifOpen] = useState(false);

  const canSeeSummary = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER']);
  const summaryQuery = useQuery({
    queryKey: ['dashboard-summary'],
    queryFn: dashboardService.getSummary,
    enabled: canSeeSummary,
  });

  const notificationsQuery = useQuery({
    queryKey: ['notifications'],
    queryFn: notificationsApi.list,
    enabled: Boolean(user),
  });

  const markReadMutation = useMutation({
    mutationFn: (id: string) => notificationsApi.markRead(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['notifications'] }),
  });

  const notifications = notificationsQuery.data ?? [];
  const unreadNotifs = notifications.filter((n) => !n.read).length;

  const badgeCounts = {
    approvals: summaryQuery.data?.pendingApprovals ?? 0,
    tasks: summaryQuery.data?.overdueTasks ?? 0,
  };

  const sidebarContent = (
    <div className="flex h-full flex-col bg-white border-r border-slate-200/80">
      <div className="flex items-center gap-3 px-5 py-4 border-b border-slate-100">
        <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-blue-600 to-violet-600 text-white font-bold shadow-sm">
          PP
        </div>
        <div className="min-w-0">
          <div className="text-sm font-bold tracking-tight text-slate-900">PeoplePilot AI</div>
          <div className="truncate text-xs text-slate-500">{user?.organizationName}</div>
        </div>
      </div>

      <nav className="flex-1 space-y-5 overflow-y-auto px-3 py-4" aria-label="Primary Navigation">
        {NAV_SECTIONS.map((section) => (
          <div key={section.title}>
            <div className="px-3 pb-1.5 text-[10px] font-semibold uppercase tracking-wider text-slate-400">
              {section.title}
            </div>
            <div className="space-y-0.5">
              {section.items.map((item) => {
                const Icon = item.icon;
                const badgeCount = item.badgeKey ? badgeCounts[item.badgeKey] : 0;
                return (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    onClick={() => setMobileOpen(false)}
                    className={({ isActive }) =>
                      cn(
                        'flex items-center justify-between gap-2 rounded-xl px-3 py-2 text-sm font-medium transition-colors',
                        isActive
                          ? 'bg-blue-50 text-blue-700'
                          : 'text-slate-600 hover:bg-slate-50 hover:text-slate-900'
                      )
                    }
                  >
                    <span className="flex items-center gap-3 min-w-0">
                      <Icon className="h-4 w-4 shrink-0" />
                      <span className="truncate">{item.label}</span>
                    </span>
                    {badgeCount > 0 && (
                      <span
                        className={cn(
                          'rounded-full px-1.5 py-0.5 text-[10px] font-semibold leading-none',
                          item.badgeKey === 'approvals'
                            ? 'bg-rose-100 text-rose-700'
                            : 'bg-amber-100 text-amber-800'
                        )}
                      >
                        {badgeCount}
                      </span>
                    )}
                  </NavLink>
                );
              })}
            </div>
          </div>
        ))}
      </nav>

      <div className="border-t border-slate-100 p-3.5">
        <div className="rounded-xl bg-slate-50 p-3">
          <div className="flex items-center gap-2.5">
            <Avatar name={user?.fullName ?? 'User'} size="sm" />
            <div className="min-w-0 flex-1">
              <div className="truncate text-xs font-semibold text-slate-900">{user?.fullName}</div>
              <div className="truncate text-[11px] text-slate-500">{user?.email}</div>
            </div>
          </div>
          <div className="mt-2.5 flex flex-wrap gap-1">
            {user?.roles.map((role) => (
              <Badge key={role} tone="violet" className="text-[10px] px-2 py-0">
                {humanizeLabel(role)}
              </Badge>
            ))}
          </div>
          <button
            type="button"
            onClick={logout}
            className="mt-3 flex w-full items-center justify-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100"
          >
            <LogOut className="h-3.5 w-3.5" />
            Sign out
          </button>
        </div>
      </div>
    </div>
  );

  return (
    <div className="min-h-screen bg-slate-50 flex">
      <aside className="hidden lg:block lg:w-64 lg:shrink-0">{sidebarContent}</aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-40 flex lg:hidden">
          <div className="fixed inset-0 bg-slate-900/40" onClick={() => setMobileOpen(false)} />
          <div className="relative z-10 w-64 max-w-[80vw]">
            <button
              type="button"
              onClick={() => setMobileOpen(false)}
              aria-label="Close navigation menu"
              className="absolute right-3 top-4 rounded-lg p-1 text-slate-500 hover:bg-slate-100"
            >
              <X className="h-4 w-4" />
            </button>
            {sidebarContent}
          </div>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-14 items-center justify-between border-b border-slate-200/80 bg-white/95 px-4 backdrop-blur lg:px-8">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              aria-label="Open navigation menu"
              className="rounded-lg p-1.5 text-slate-600 hover:bg-slate-100 lg:hidden"
            >
              <Menu className="h-5 w-5" />
            </button>
            <div className="flex items-center gap-2">
              <span className="h-2 w-2 rounded-full bg-emerald-500" aria-hidden="true" />
              <span className="text-sm font-semibold text-slate-800">{user?.organizationName}</span>
              <span className="hidden text-xs text-slate-400 sm:inline">({user?.organizationSlug})</span>
            </div>
          </div>
          <div className="relative flex items-center gap-2">
            <button
              type="button"
              aria-label="Notifications"
              onClick={() => setNotifOpen((prev) => !prev)}
              className="relative inline-flex h-8 w-8 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-600 hover:bg-slate-50"
            >
              <Bell className="h-4 w-4" />
              {unreadNotifs > 0 && (
                <span className="absolute -right-1 -top-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-rose-600 px-1 text-[10px] font-bold text-white">
                  {unreadNotifs}
                </span>
              )}
            </button>

            {notifOpen && (
              <div className="absolute right-0 top-11 z-40 w-80 sm:w-96 rounded-2xl border border-slate-200 bg-white p-3 shadow-xl">
                <div className="mb-2 flex items-center justify-between px-1">
                  <span className="text-xs font-semibold text-slate-900">
                    Notifications ({unreadNotifs} unread)
                  </span>
                  <button
                    type="button"
                    onClick={() => setNotifOpen(false)}
                    className="text-xs text-slate-400 hover:text-slate-600"
                  >
                    Close
                  </button>
                </div>
                <div className="max-h-80 space-y-1.5 overflow-y-auto">
                  {notifications.length === 0 ? (
                    <p className="py-6 text-center text-xs text-slate-400">No notifications yet.</p>
                  ) : (
                    notifications.map((n) => (
                      <button
                        key={n.id}
                        type="button"
                        onClick={() => {
                          if (!n.read) markReadMutation.mutate(n.id);
                          setNotifOpen(false);
                          if (n.linkUrl) navigate(n.linkUrl);
                        }}
                        className={`w-full rounded-xl border p-2.5 text-left transition-colors ${
                          n.read
                            ? 'border-slate-100 bg-white hover:bg-slate-50'
                            : 'border-blue-100 bg-blue-50/50 hover:bg-blue-50'
                        }`}
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="truncate text-xs font-semibold text-slate-900">{n.title}</span>
                          {!n.read && <span className="h-2 w-2 shrink-0 rounded-full bg-blue-600" />}
                        </div>
                        <p className="mt-0.5 line-clamp-2 text-[11px] text-slate-600">{n.message}</p>
                        <div className="mt-1 text-[10px] text-slate-400">{formatShortDateTime(n.createdAt)}</div>
                      </button>
                    ))
                  )}
                </div>
              </div>
            )}

            <Link
              to="/ai-copilot"
              className="inline-flex items-center gap-1.5 rounded-lg border border-violet-200 bg-violet-50/70 px-3 py-1.5 text-xs font-medium text-violet-700 hover:bg-violet-100/70 transition-colors"
            >
              <Sparkles className="h-3.5 w-3.5" />
              Ask AI Copilot
            </Link>
          </div>
        </header>

        <main className="flex-1 p-4 lg:p-8">
          <div className="mx-auto max-w-7xl">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  );
}
