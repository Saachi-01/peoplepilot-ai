import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, Play, Plus, ShieldCheck } from 'lucide-react';
import { Link } from 'react-router-dom';
import { offboardingApi } from '@/services/workflowService';
import { employeeService } from '@/services/employeeService';
import { ApiClientError } from '@/services/apiClient';
import { useAuth } from '@/store/AuthContext';
import { formatShortDate, humanizeLabel } from '@/utils/format';
import type { OffboardingStatus, OffboardingWorkflow } from '@/types/api';
import { Avatar } from '@/components/ui/Avatar';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';
import { Modal } from '@/components/ui/Modal';
import { Input, Select } from '@/components/ui/Input';

export function Offboarding() {
  const { hasAnyRole } = useAuth();
  const queryClient = useQueryClient();
  const canInitiate = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER']);
  const isItAdmin = hasAnyRole(['IT_ADMIN']);
  const isManager = hasAnyRole(['MANAGER']);

  const [createOpen, setCreateOpen] = useState(false);
  const [employeeId, setEmployeeId] = useState('');
  const [exitType, setExitType] = useState('RESIGNATION');
  const [exitReason, setExitReason] = useState('');
  const [resignationDate, setResignationDate] = useState(new Date().toISOString().slice(0, 10));
  const [lastWorkingDay, setLastWorkingDay] = useState(new Date().toISOString().slice(0, 10));
  const [actionError, setActionError] = useState<string | null>(null);

  const workflowsQuery = useQuery({
    queryKey: ['offboarding-workflows'],
    queryFn: offboardingApi.list,
  });

  const employeesQuery = useQuery({
    queryKey: ['employees-for-offboarding'],
    queryFn: () => employeeService.list({ size: 100 }),
    enabled: canInitiate,
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['offboarding-workflows'] });
    queryClient.invalidateQueries({ queryKey: ['approvals'] });
    queryClient.invalidateQueries({ queryKey: ['tasks'] });
    queryClient.invalidateQueries({ queryKey: ['employees'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
  };

  const createMutation = useMutation({
    mutationFn: () =>
      offboardingApi.create({ employeeId, exitType, exitReason, resignationDate, lastWorkingDay }),
    onSuccess: () => {
      setActionError(null);
      setCreateOpen(false);
      setEmployeeId('');
      setExitReason('');
      invalidate();
    },
    onError: (err) =>
      setActionError(err instanceof ApiClientError ? err.message : 'Failed to initiate offboarding'),
  });

  const startMutation = useMutation({
    mutationFn: ({ id, version }: { id: string; version: number }) => offboardingApi.start(id, version),
    onSuccess: () => {
      setActionError(null);
      invalidate();
    },
    onError: (err) =>
      setActionError(err instanceof ApiClientError ? err.message : 'Failed to start offboarding'),
  });

  const transitionMutation = useMutation({
    mutationFn: ({
      id,
      targetStatus,
      version,
      managerCleared,
      assetReturned,
      itCleared,
      hrCleared,
    }: {
      id: string;
      targetStatus: OffboardingStatus;
      version: number;
      managerCleared?: boolean;
      assetReturned?: boolean;
      itCleared?: boolean;
      hrCleared?: boolean;
    }) =>
      offboardingApi.transition(id, {
        targetStatus,
        version,
        managerCleared,
        assetReturned,
        itCleared,
        hrCleared,
      }),
    onSuccess: () => {
      setActionError(null);
      invalidate();
    },
    onError: (err) =>
      setActionError(err instanceof ApiClientError ? err.message : 'Offboarding transition blocked'),
  });

  const renderNextAction = (wf: OffboardingWorkflow) => {
    if (wf.status === 'INITIATED' && canInitiate) {
      return (
        <Button size="sm" onClick={() => startMutation.mutate({ id: wf.id, version: wf.version })}>
          <Play className="h-3.5 w-3.5" />
          Start Exit Checklist
        </Button>
      );
    }
    if (wf.status === 'MANAGER_CLEARANCE' && (canInitiate || isManager)) {
      return (
        <Button
          size="sm"
          variant="outline"
          onClick={() =>
            transitionMutation.mutate({
              id: wf.id,
              targetStatus: 'ASSET_RETURN_PENDING',
              version: wf.version,
              managerCleared: true,
            })
          }
        >
          Clear Manager Handover
        </Button>
      );
    }
    if (wf.status === 'ASSET_RETURN_PENDING' && (canInitiate || isItAdmin)) {
      return (
        <Button
          size="sm"
          variant="outline"
          onClick={() =>
            transitionMutation.mutate({
              id: wf.id,
              targetStatus: 'IT_CLEARANCE_PENDING',
              version: wf.version,
              assetReturned: true,
            })
          }
        >
          Confirm Asset Return
        </Button>
      );
    }
    if (wf.status === 'IT_CLEARANCE_PENDING' && (canInitiate || isItAdmin)) {
      return (
        <Button
          size="sm"
          variant="secondary"
          onClick={() =>
            transitionMutation.mutate({
              id: wf.id,
              targetStatus: 'HR_CLEARANCE_PENDING',
              version: wf.version,
              itCleared: true,
            })
          }
        >
          <ShieldCheck className="h-3.5 w-3.5" />
          Execute IT Revocation
        </Button>
      );
    }
    if ((wf.status === 'HR_CLEARANCE_PENDING' || wf.status === 'AWAITING_FINAL_APPROVAL') && canInitiate) {
      return (
        <Button
          size="sm"
          onClick={() =>
            transitionMutation.mutate({
              id: wf.id,
              targetStatus: 'COMPLETED',
              version: wf.version,
              hrCleared: true,
            })
          }
        >
          Complete Final Exit
        </Button>
      );
    }
    return null;
  };

  const workflows = workflowsQuery.data ?? [];
  const employees = employeesQuery.data?.items ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Offboarding & Exits</h1>
          <p className="text-sm text-slate-500">
            Track knowledge transfer, laptop recovery, and approval-gated access revocation.
          </p>
        </div>
        {canInitiate && (
          <Button
            onClick={() => {
              setActionError(null);
              setCreateOpen(true);
            }}
          >
            <Plus className="h-4 w-4" />
            Initiate Offboarding
          </Button>
        )}
      </div>

      <div className="flex flex-col gap-2 rounded-xl border border-slate-200/80 bg-white px-4 py-3 text-xs text-slate-600 sm:flex-row sm:items-center sm:justify-between">
        <span>
          <strong className="text-slate-900">Safety Gate:</strong> IT account deactivation and final exit clearance always require an approved request.
        </span>
        <Link to="/approvals" className="font-semibold text-blue-600 hover:underline shrink-0">
          Review Pending Approvals →
        </Link>
      </div>

      {actionError && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
          {actionError}
        </div>
      )}

      <Card className="overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-slate-100 bg-slate-50/80 text-xs text-slate-500">
              <tr>
                <th scope="col" className="px-5 py-3.5 font-medium">Employee</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Last Working Day</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Current Stage</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Clearance Steps</th>
                <th scope="col" className="px-5 py-3.5 text-right font-medium">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {workflowsQuery.isLoading ? (
                <tr>
                  <td colSpan={5} className="px-5 py-8 text-center text-slate-400">
                    Loading offboarding workflows...
                  </td>
                </tr>
              ) : workflows.length === 0 ? (
                <tr>
                  <td colSpan={5} className="px-5 py-8 text-center text-slate-400">
                    No offboarding workflows found.
                  </td>
                </tr>
              ) : (
                workflows.map((wf) => {
                  const steps = [
                    { label: 'Manager', done: wf.managerCleared },
                    { label: 'Assets', done: wf.assetReturned },
                    { label: 'IT', done: wf.itCleared },
                    { label: 'HR', done: wf.hrCleared },
                  ];
                  return (
                    <tr key={wf.id} className="hover:bg-slate-50/60">
                      <td className="px-5 py-3.5">
                        <div className="flex items-center gap-3">
                          <Avatar name={wf.employeeName} size="sm" />
                          <div>
                            <div className="font-medium text-slate-900">{wf.employeeName}</div>
                            <div className="text-xs text-slate-500">
                              {wf.employeeCode} · {humanizeLabel(wf.exitType)}
                            </div>
                          </div>
                        </div>
                      </td>
                      <td className="px-5 py-3.5 text-slate-600">{formatShortDate(wf.lastWorkingDay)}</td>
                      <td className="px-5 py-3.5">
                        <Badge tone={wf.status === 'COMPLETED' ? 'emerald' : 'amber'}>
                          {humanizeLabel(wf.status)}
                        </Badge>
                      </td>
                      <td className="px-5 py-3.5">
                        <div className="flex flex-wrap gap-1.5">
                          {steps.map((s) => (
                            <span
                              key={s.label}
                              className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[11px] font-medium ${
                                s.done
                                  ? 'bg-emerald-50 text-emerald-700 border border-emerald-200/80'
                                  : 'bg-slate-100 text-slate-500'
                              }`}
                            >
                              {s.done && <Check className="h-3 w-3" />}
                              {s.label}
                            </span>
                          ))}
                        </div>
                      </td>
                      <td className="px-5 py-3.5 text-right">{renderNextAction(wf)}</td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </Card>

      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Initiate Offboarding"
        description="IT account deactivation and final clearance remain blocked until human approvals pass."
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label htmlFor="off-emp" className="mb-1 block text-xs font-medium text-slate-700">
              Employee *
            </label>
            <Select id="off-emp" required value={employeeId} onChange={(e) => setEmployeeId(e.target.value)}>
              <option value="">Select employee</option>
              {employees.map((e) => (
                <option key={e.id} value={e.id}>
                  {e.fullName} ({e.employeeCode}) — {humanizeLabel(e.lifecycleStatus)}
                </option>
              ))}
            </Select>
          </div>
          <div className="grid grid-cols-2 gap-4">
            <div>
              <label htmlFor="off-type" className="mb-1 block text-xs font-medium text-slate-700">
                Exit Type *
              </label>
              <Select id="off-type" value={exitType} onChange={(e) => setExitType(e.target.value)}>
                <option value="RESIGNATION">Resignation</option>
                <option value="CONTRACT_END">Contract End</option>
                <option value="RETIREMENT">Retirement</option>
              </Select>
            </div>
            <div>
              <label htmlFor="off-lwd" className="mb-1 block text-xs font-medium text-slate-700">
                Last Working Day *
              </label>
              <Input
                id="off-lwd"
                type="date"
                required
                value={lastWorkingDay}
                onChange={(e) => setLastWorkingDay(e.target.value)}
              />
            </div>
          </div>
          <div>
            <label htmlFor="off-resign" className="mb-1 block text-xs font-medium text-slate-700">
              Resignation / Notice Date
            </label>
            <Input
              id="off-resign"
              type="date"
              value={resignationDate}
              onChange={(e) => setResignationDate(e.target.value)}
            />
          </div>
          <div>
            <label htmlFor="off-reason" className="mb-1 block text-xs font-medium text-slate-700">
              Reason / Notes
            </label>
            <Input
              id="off-reason"
              placeholder="Optional context for HR & manager clearance"
              value={exitReason}
              onChange={(e) => setExitReason(e.target.value)}
            />
          </div>
          <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
            <Button variant="outline" onClick={() => setCreateOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={createMutation.isPending}>
              {createMutation.isPending ? 'Initiating...' : 'Initiate Offboarding'}
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
