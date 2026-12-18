import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Server, Settings as SettingsIcon } from 'lucide-react';
import { useAuth } from '@/store/AuthContext';
import { integrationsApi } from '@/services/workflowService';
import { humanizeLabel } from '@/utils/format';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';
import { Button } from '@/components/ui/Button';

export function Settings() {
  const { user, hasAnyRole } = useAuth();
  const queryClient = useQueryClient();
  const canViewIntegrations = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'IT_ADMIN']);
  const isSuperAdmin = hasAnyRole(['SUPER_ADMIN']);

  const integrationsQuery = useQuery({
    queryKey: ['integrations'],
    queryFn: integrationsApi.list,
    enabled: canViewIntegrations,
  });

  const systemHealthQuery = useQuery({
    queryKey: ['system-health'],
    queryFn: integrationsApi.systemHealth,
    enabled: canViewIntegrations,
  });

  const toggleMutation = useMutation({
    mutationFn: ({ providerType, providerName, mode, enabled }: {
      providerType: string;
      providerName: string;
      mode: string;
      enabled: boolean;
    }) => integrationsApi.update(providerType, { providerName, mode, enabled }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['integrations'] }),
  });

  const integrations = integrationsQuery.data ?? [];
  const systemHealth = systemHealthQuery.data ?? [];

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Organization & Settings</h1>
        <p className="text-sm text-slate-500">
          Tenant configuration, live infrastructure verification, and integration adapters.
        </p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Tenant Profile</CardTitle>
        </CardHeader>
        <CardContent className="grid grid-cols-1 gap-4 sm:grid-cols-3 text-sm">
          <div>
            <div className="text-xs text-slate-500">Organization</div>
            <div className="font-semibold text-slate-900">{user?.organizationName}</div>
          </div>
          <div>
            <div className="text-xs text-slate-500">Tenant Slug</div>
            <div className="font-mono text-slate-800">{user?.organizationSlug}</div>
          </div>
          <div>
            <div className="text-xs text-slate-500">Your Roles</div>
            <div className="mt-1 flex flex-wrap gap-1">
              {user?.roles.map((r) => (
                <Badge key={r} tone="violet">{humanizeLabel(r)}</Badge>
              ))}
            </div>
          </div>
        </CardContent>
      </Card>

      {canViewIntegrations && (
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Server className="h-4 w-4 text-emerald-600" />
              Verified System Connections
            </CardTitle>
          </CardHeader>
          <CardContent className="grid grid-cols-1 gap-3 md:grid-cols-3">
            {systemHealth.map((item) => (
              <div key={item.component} className="rounded-xl border border-slate-200 p-3.5 text-xs space-y-1">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-semibold text-slate-900">{item.component}</span>
                  <Badge tone={item.status === 'CONNECTED' ? 'emerald' : 'neutral'}>
                    {item.status === 'CONNECTED' ? 'Connected' : 'Not Connected'}
                  </Badge>
                </div>
                <div className="text-[11px] text-slate-500 truncate" title={item.detail}>
                  {item.detail}
                </div>
              </div>
            ))}
          </CardContent>
        </Card>
      )}

      {canViewIntegrations && (
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <SettingsIcon className="h-4 w-4 text-blue-600" />
              Integration Adapters & MCP Providers
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-3">
            {integrations.length === 0 ? (
              <p className="text-sm text-slate-400">No integration adapters configured yet.</p>
            ) : (
              integrations.map((cfg) => (
                <div
                  key={cfg.id}
                  className="flex flex-col gap-3 rounded-xl border border-slate-200 p-4 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-semibold text-slate-900">{cfg.providerName}</span>
                      <Badge tone={cfg.mode === 'NOT_CONNECTED' ? 'neutral' : cfg.mode === 'MOCK_DEMO' ? 'amber' : 'emerald'}>
                        {cfg.mode === 'MOCK_DEMO' ? 'Demo Mode' : humanizeLabel(cfg.mode)}
                      </Badge>
                      <Badge tone={cfg.enabled ? 'blue' : 'neutral'}>
                        {cfg.enabled ? 'Enabled' : 'Disabled'}
                      </Badge>
                    </div>
                    <div className="mt-0.5 text-xs text-slate-500">Category: {humanizeLabel(cfg.providerType)}</div>
                  </div>

                  {isSuperAdmin && (
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={toggleMutation.isPending}
                      onClick={() =>
                        toggleMutation.mutate({
                          providerType: cfg.providerType,
                          providerName: cfg.providerName,
                          mode: cfg.mode,
                          enabled: !cfg.enabled,
                        })
                      }
                    >
                      {cfg.enabled ? 'Disable' : 'Enable'}
                    </Button>
                  )}
                </div>
              ))
            )}
          </CardContent>
        </Card>
      )}
    </div>
  );
}
