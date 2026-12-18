import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, ShieldCheck, X } from 'lucide-react';
import { approvalApi } from '@/services/workflowService';
import { ApiClientError } from '@/services/apiClient';
import { useAuth } from '@/store/AuthContext';
import { formatShortDateTime, humanizeLabel } from '@/utils/format';
import type { ApprovalStatus } from '@/types/api';
import { Button } from '@/components/ui/Button';
import { Card, CardContent } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';
import { Input } from '@/components/ui/Input';

function approvalTone(status: ApprovalStatus) {
  switch (status) {
    case 'APPROVED':
      return 'emerald';
    case 'REJECTED':
    case 'EXPIRED':
      return 'rose';
    case 'PENDING':
      return 'amber';
    default:
      return 'neutral';
  }
}

export function Approvals() {
  const { hasAnyRole } = useAuth();
  const queryClient = useQueryClient();
  const canDecide = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN']);
  const canView = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER']);

  const [statusFilter, setStatusFilter] = useState<string>('PENDING');
  const [notesById, setNotesById] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);

  const approvalsQuery = useQuery({
    queryKey: ['approvals', statusFilter],
    queryFn: () => approvalApi.list((statusFilter || undefined) as ApprovalStatus | undefined),
    enabled: canView,
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['approvals'] });
    queryClient.invalidateQueries({ queryKey: ['offboarding-workflows'] });
    queryClient.invalidateQueries({ queryKey: ['onboarding-workflows'] });
    queryClient.invalidateQueries({ queryKey: ['documents'] });
    queryClient.invalidateQueries({ queryKey: ['notifications'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
  };

  const approveMutation = useMutation({
    mutationFn: ({ id, version }: { id: string; version: number }) =>
      approvalApi.approve(id, version, notesById[id]),
    onSuccess: () => {
      setError(null);
      invalidate();
    },
    onError: (err) => setError(err instanceof ApiClientError ? err.message : 'Approval action failed'),
  });

  const rejectMutation = useMutation({
    mutationFn: ({ id, version, reason }: { id: string; version: number; reason: string }) =>
      approvalApi.reject(id, version, reason),
    onSuccess: () => {
      setError(null);
      invalidate();
    },
    onError: (err) => setError(err instanceof ApiClientError ? err.message : 'Rejection failed'),
  });

  const handleReject = (id: string, version: number) => {
    const reason = (notesById[id] ?? '').trim();
    if (!reason) {
      setError('Please enter a rejection reason in the decision note box before rejecting.');
      return;
    }
    setError(null);
    rejectMutation.mutate({ id, version, reason });
  };

  if (!canView) {
    return (
      <Card>
        <CardContent className="py-10 text-center text-sm text-slate-500">
          Approvals are restricted to HR, IT, and Manager roles.
        </CardContent>
      </Card>
    );
  }

  const approvals = approvalsQuery.data ?? [];

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Approval Queue</h1>
        <p className="text-sm text-slate-500">
          Sensitive actions such as account deactivation, final exit clearance, and document overrides require sign-off.
        </p>
      </div>

      <div role="tablist" aria-label="Approval status filters" className="flex flex-wrap gap-2">
        {[
          { label: 'Pending Review', value: 'PENDING' },
          { label: 'Approved', value: 'APPROVED' },
          { label: 'Rejected', value: 'REJECTED' },
          { label: 'All History', value: '' },
        ].map((tab) => (
          <button
            key={tab.label}
            type="button"
            role="tab"
            aria-selected={statusFilter === tab.value}
            onClick={() => setStatusFilter(tab.value)}
            className={`rounded-full px-3.5 py-1.5 text-xs font-medium transition-colors ${
              statusFilter === tab.value
                ? 'bg-slate-900 text-white'
                : 'border border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
          {error}
        </div>
      )}

      {approvalsQuery.isLoading ? (
        <Card>
          <CardContent className="py-8 text-center text-sm text-slate-400">
            Loading approvals...
          </CardContent>
        </Card>
      ) : approvals.length === 0 ? (
        <Card>
          <CardContent className="py-10 text-center text-sm text-slate-500">
            No approvals match the selected status.
          </CardContent>
        </Card>
      ) : (
        <div className="space-y-4">
          {approvals.map((app) => (
            <Card key={app.id}>
              <CardContent className="flex flex-col gap-4 p-5 lg:flex-row lg:items-center lg:justify-between">
                <div className="space-y-1.5">
                  <div className="flex flex-wrap items-center gap-2">
                    <ShieldCheck className="h-4 w-4 text-violet-600" />
                    <span className="font-semibold text-slate-900">{humanizeLabel(app.actionType)}</span>
                    <Badge tone={approvalTone(app.status)}>{humanizeLabel(app.status)}</Badge>
                  </div>
                  <p className="text-sm text-slate-700">{app.reason}</p>
                  <p className="text-xs text-slate-500">
                    {humanizeLabel(app.targetEntityType)} · Requested {formatShortDateTime(app.requestedAt)}
                  </p>
                  {app.decisionNotes && (
                    <p className="text-xs text-slate-600">Decision note: {app.decisionNotes}</p>
                  )}
                </div>

                {canDecide && app.status === 'PENDING' && (
                  <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
                    <Input
                      aria-label={`Decision notes for ${app.actionType}`}
                      placeholder="Decision notes (required to reject)..."
                      className="sm:w-56"
                      value={notesById[app.id] ?? ''}
                      onChange={(e) => setNotesById((prev) => ({ ...prev, [app.id]: e.target.value }))}
                    />
                    <div className="flex gap-2">
                      <Button
                        size="sm"
                        disabled={approveMutation.isPending}
                        onClick={() => approveMutation.mutate({ id: app.id, version: app.version })}
                      >
                        <Check className="h-3.5 w-3.5" />
                        Approve
                      </Button>
                      <Button
                        size="sm"
                        variant="danger"
                        disabled={rejectMutation.isPending}
                        onClick={() => handleReject(app.id, app.version)}
                      >
                        <X className="h-3.5 w-3.5" />
                        Reject
                      </Button>
                    </div>
                  </div>
                )}
              </CardContent>
            </Card>
          ))}
        </div>
      )}
    </div>
  );
}
