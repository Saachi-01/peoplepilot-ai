import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, ListChecks, Play, Plus } from 'lucide-react';
import { onboardingApi, taskApi } from '@/services/workflowService';
import { employeeService } from '@/services/employeeService';
import { ApiClientError } from '@/services/apiClient';
import { useAuth } from '@/store/AuthContext';
import { formatShortDate, humanizeLabel } from '@/utils/format';
import type { OnboardingStatus, OnboardingWorkflow } from '@/types/api';
import { Avatar } from '@/components/ui/Avatar';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';
import { Modal } from '@/components/ui/Modal';
import { Input, Select } from '@/components/ui/Input';

function statusTone(status: OnboardingStatus) {
  switch (status) {
    case 'COMPLETED':
      return 'emerald';
    case 'IN_PROGRESS':
    case 'READY_FOR_JOINING':
      return 'blue';
    case 'AWAITING_APPROVAL':
    case 'AWAITING_DOCUMENTS':
    case 'AWAITING_IT_SETUP':
      return 'amber';
    case 'FAILED':
    case 'CANCELLED':
      return 'rose';
    default:
      return 'neutral';
  }
}

export function Onboarding() {
  const { hasAnyRole } = useAuth();
  const queryClient = useQueryClient();
  const canManage = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER']);

  const [createOpen, setCreateOpen] = useState(false);
  const [selectedEmployeeId, setSelectedEmployeeId] = useState('');
  const [targetJoiningDate, setTargetJoiningDate] = useState('');
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusFilter, setStatusFilter] = useState<string>('');
  const [inspectedWorkflowId, setInspectedWorkflowId] = useState<string | null>(null);
  const [selectedWorkflowModal, setSelectedWorkflowModal] = useState<OnboardingWorkflow | null>(null);

  const workflowsQuery = useQuery({
    queryKey: ['onboarding-workflows'],
    queryFn: onboardingApi.list,
  });

  const employeesQuery = useQuery({
    queryKey: ['employees-for-onboarding'],
    queryFn: () => employeeService.list({ size: 100 }),
    enabled: canManage,
  });

  const workflows = workflowsQuery.data ?? [];
  const filteredWorkflows = statusFilter
    ? workflows.filter((w) => w.status === statusFilter)
    : workflows;

  const activeChecklistWf =
    workflows.find((w) => w.id === inspectedWorkflowId) ??
    filteredWorkflows.find((w) => w.status !== 'COMPLETED' && w.status !== 'DRAFT') ??
    filteredWorkflows[0] ??
    null;

  const activeTasksQuery = useQuery({
    queryKey: ['onboarding-tasks', activeChecklistWf?.id],
    queryFn: () => onboardingApi.tasks(activeChecklistWf!.id),
    enabled: Boolean(activeChecklistWf?.id),
  });

  const modalTasksQuery = useQuery({
    queryKey: ['onboarding-tasks', selectedWorkflowModal?.id],
    queryFn: () => onboardingApi.tasks(selectedWorkflowModal!.id),
    enabled: Boolean(selectedWorkflowModal?.id),
  });

  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ['onboarding-workflows'] });
    queryClient.invalidateQueries({ queryKey: ['onboarding-tasks'] });
    queryClient.invalidateQueries({ queryKey: ['tasks'] });
    queryClient.invalidateQueries({ queryKey: ['employees'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
  };

  const createMutation = useMutation({
    mutationFn: () =>
      onboardingApi.create({
        employeeId: selectedEmployeeId,
        targetJoiningDate: targetJoiningDate || undefined,
      }),
    onSuccess: (created) => {
      setActionError(null);
      setCreateOpen(false);
      setSelectedEmployeeId('');
      setTargetJoiningDate('');
      setInspectedWorkflowId(created.id);
      invalidateAll();
    },
    onError: (err) =>
      setActionError(err instanceof ApiClientError ? err.message : 'Failed to create onboarding workflow'),
  });

  const startMutation = useMutation({
    mutationFn: ({ id, version }: { id: string; version: number }) => onboardingApi.start(id, version),
    onSuccess: (updated) => {
      setActionError(null);
      setInspectedWorkflowId(updated.id);
      invalidateAll();
    },
    onError: (err) =>
      setActionError(err instanceof ApiClientError ? err.message : 'Failed to start onboarding'),
  });

  const transitionMutation = useMutation({
    mutationFn: ({ id, targetStatus, version }: { id: string; targetStatus: OnboardingStatus; version: number }) =>
      onboardingApi.transition(id, targetStatus, version),
    onSuccess: () => {
      setActionError(null);
      invalidateAll();
    },
    onError: (err) =>
      setActionError(err instanceof ApiClientError ? err.message : 'Failed to update onboarding status'),
  });

  const completeTaskMutation = useMutation({
    mutationFn: ({ id, version }: { id: string; version: number }) => taskApi.complete(id, version),
    onSuccess: () => {
      setActionError(null);
      invalidateAll();
    },
    onError: (err) =>
      setActionError(err instanceof ApiClientError ? err.message : 'Failed to complete task'),
  });

  const employees = employeesQuery.data?.items ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Onboarding Workflows</h1>
          <p className="text-sm text-slate-500">
            Track new-hire readiness, required checklists, IT setup, and joining dates.
          </p>
        </div>
        {canManage && (
          <Button
            onClick={() => {
              setActionError(null);
              setCreateOpen(true);
            }}
          >
            <Plus className="h-4 w-4" />
            Create Onboarding
          </Button>
        )}
      </div>

      <div className="flex flex-wrap gap-2">
        {[
          { label: 'All', value: '' },
          { label: 'In Progress', value: 'IN_PROGRESS' },
          { label: 'Awaiting Documents', value: 'AWAITING_DOCUMENTS' },
          { label: 'Draft', value: 'DRAFT' },
          { label: 'Completed', value: 'COMPLETED' },
        ].map((tab) => (
          <button
            key={tab.label}
            type="button"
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
                <th scope="col" className="px-5 py-3.5 font-medium">Joining Date</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Stage</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Progress</th>
                <th scope="col" className="px-5 py-3.5 text-right font-medium">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {workflowsQuery.isLoading ? (
                <tr>
                  <td colSpan={5} className="px-5 py-8 text-center text-slate-400">
                    Loading onboarding workflows...
                  </td>
                </tr>
              ) : filteredWorkflows.length === 0 ? (
                <tr>
                  <td colSpan={5} className="px-5 py-8 text-center text-slate-400">
                    No onboarding workflows found for this filter.
                  </td>
                </tr>
              ) : (
                filteredWorkflows.map((wf) => (
                  <tr
                    key={wf.id}
                    onClick={() => setInspectedWorkflowId(wf.id)}
                    className={`cursor-pointer transition-colors ${
                      activeChecklistWf?.id === wf.id ? 'bg-blue-50/40' : 'hover:bg-slate-50/60'
                    }`}
                  >
                    <td className="px-5 py-3.5">
                      <div className="flex items-center gap-3">
                        <Avatar name={wf.employeeName} size="sm" />
                        <div>
                          <div className="font-medium text-slate-900">{wf.employeeName}</div>
                          <div className="text-xs text-slate-500">
                            {wf.employeeCode} · {wf.designation} {wf.departmentName ? `· ${wf.departmentName}` : ''}
                          </div>
                        </div>
                      </div>
                    </td>
                    <td className="px-5 py-3.5 text-slate-600">{formatShortDate(wf.targetJoiningDate)}</td>
                    <td className="px-5 py-3.5">
                      <Badge tone={statusTone(wf.status)}>{humanizeLabel(wf.status)}</Badge>
                    </td>
                    <td className="px-5 py-3.5 w-48">
                      <div className="flex items-center gap-2">
                        <div className="h-2 flex-1 rounded-full bg-slate-100 overflow-hidden">
                          <div
                            className="h-full rounded-full bg-blue-600 transition-all"
                            style={{ width: `${wf.progressPercent}%` }}
                          />
                        </div>
                        <span className="text-xs font-medium text-slate-700">{wf.progressPercent}%</span>
                      </div>
                    </td>
                    <td className="px-5 py-3.5 text-right" onClick={(e) => e.stopPropagation()}>
                      <div className="inline-flex flex-wrap justify-end gap-2">
                        <Button variant="outline" size="sm" onClick={() => setSelectedWorkflowModal(wf)}>
                          View Tasks
                        </Button>
                        {canManage && (wf.status === 'DRAFT' || wf.status === 'FAILED') && (
                          <Button
                            size="sm"
                            disabled={startMutation.isPending}
                            onClick={() => startMutation.mutate({ id: wf.id, version: wf.version })}
                          >
                            <Play className="h-3.5 w-3.5" />
                            Start Onboarding
                          </Button>
                        )}
                        {canManage &&
                          (wf.status === 'IN_PROGRESS' ||
                            wf.status === 'READY_FOR_JOINING' ||
                            wf.status === 'AWAITING_DOCUMENTS' ||
                            wf.status === 'AWAITING_IT_SETUP') && (
                            <Button
                              variant="secondary"
                              size="sm"
                              disabled={transitionMutation.isPending}
                              onClick={() =>
                                transitionMutation.mutate({
                                  id: wf.id,
                                  targetStatus: 'COMPLETED',
                                  version: wf.version,
                                })
                              }
                            >
                              <CheckCircle2 className="h-3.5 w-3.5" />
                              Complete
                            </Button>
                          )}
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </Card>

      {activeChecklistWf && (
        <Card>
          <CardHeader className="flex flex-row items-center justify-between">
            <CardTitle className="flex items-center gap-2">
              <ListChecks className="h-4 w-4 text-blue-600" />
              Checklist for {activeChecklistWf.employeeName} ({activeChecklistWf.employeeCode})
            </CardTitle>
            <Badge tone={statusTone(activeChecklistWf.status)}>
              {humanizeLabel(activeChecklistWf.status)}
            </Badge>
          </CardHeader>
          <CardContent className="space-y-2.5">
            {activeTasksQuery.isLoading ? (
              <p className="text-sm text-slate-400">Loading checklist tasks...</p>
            ) : (activeTasksQuery.data ?? []).length === 0 ? (
              <p className="text-sm text-slate-500">
                No tasks generated yet. Click <strong>Start Onboarding</strong> above to provision HR, IT, and document tasks automatically.
              </p>
            ) : (
              <div className="grid grid-cols-1 gap-2.5 md:grid-cols-2">
                {(activeTasksQuery.data ?? []).map((task) => (
                  <div
                    key={task.id}
                    className="flex items-center justify-between gap-3 rounded-xl border border-slate-200/80 bg-slate-50/40 p-3.5"
                  >
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="truncate text-sm font-medium text-slate-900">{task.title}</span>
                        <Badge tone="neutral">{humanizeLabel(task.category)}</Badge>
                      </div>
                      <div className="mt-1 text-xs text-slate-500">
                        Due {formatShortDate(task.dueDate)}
                        {task.description ? ` · ${task.description}` : ''}
                      </div>
                    </div>
                    {task.status === 'COMPLETED' ? (
                      <Badge tone="emerald">Done</Badge>
                    ) : (
                      <Button
                        size="sm"
                        variant="outline"
                        disabled={completeTaskMutation.isPending}
                        onClick={() => completeTaskMutation.mutate({ id: task.id, version: task.version })}
                      >
                        Mark Done
                      </Button>
                    )}
                  </div>
                ))}
              </div>
            )}
          </CardContent>
        </Card>
      )}

      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Create Onboarding Workflow"
        description="Select an employee to initiate an onboarding pipeline."
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label htmlFor="onb-emp" className="mb-1 block text-xs font-medium text-slate-700">
              Employee *
            </label>
            <Select
              id="onb-emp"
              required
              value={selectedEmployeeId}
              onChange={(e) => setSelectedEmployeeId(e.target.value)}
            >
              <option value="">Select employee</option>
              {employees.map((e) => (
                <option key={e.id} value={e.id}>
                  {e.fullName} ({e.employeeCode}) — {humanizeLabel(e.lifecycleStatus)}
                </option>
              ))}
            </Select>
          </div>
          <div>
            <label htmlFor="onb-date" className="mb-1 block text-xs font-medium text-slate-700">
              Target Joining Date (optional)
            </label>
            <Input
              id="onb-date"
              type="date"
              value={targetJoiningDate}
              onChange={(e) => setTargetJoiningDate(e.target.value)}
            />
          </div>
          <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
            <Button variant="outline" onClick={() => setCreateOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={createMutation.isPending}>
              {createMutation.isPending ? 'Creating...' : 'Create Workflow'}
            </Button>
          </div>
        </form>
      </Modal>

      <Modal
        open={Boolean(selectedWorkflowModal)}
        onClose={() => setSelectedWorkflowModal(null)}
        title={selectedWorkflowModal ? `Onboarding Tasks — ${selectedWorkflowModal.employeeName}` : 'Onboarding Tasks'}
        description="All mandatory tasks must be completed before marking onboarding completed."
      >
        <div className="space-y-3">
          {modalTasksQuery.isLoading ? (
            <p className="text-sm text-slate-500">Loading tasks...</p>
          ) : (modalTasksQuery.data ?? []).length === 0 ? (
            <p className="text-sm text-slate-500">No tasks generated yet. Start onboarding to provision tasks.</p>
          ) : (
            (modalTasksQuery.data ?? []).map((task) => (
              <div
                key={task.id}
                className="flex items-center justify-between gap-3 rounded-xl border border-slate-200 p-3"
              >
                <div>
                  <div className="flex items-center gap-2">
                    <span className="text-sm font-medium text-slate-900">{task.title}</span>
                    <Badge tone="neutral">{humanizeLabel(task.category)}</Badge>
                  </div>
                  {task.description && <p className="mt-0.5 text-xs text-slate-500">{task.description}</p>}
                </div>
                {task.status === 'COMPLETED' ? (
                  <Badge tone="emerald">Completed</Badge>
                ) : (
                  <Button
                    size="sm"
                    variant="outline"
                    disabled={completeTaskMutation.isPending}
                    onClick={() => completeTaskMutation.mutate({ id: task.id, version: task.version })}
                  >
                    Mark Done
                  </Button>
                )}
              </div>
            ))
          )}
        </div>
      </Modal>
    </div>
  );
}
