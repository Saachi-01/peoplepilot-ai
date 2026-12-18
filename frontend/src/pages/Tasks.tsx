import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Plus } from 'lucide-react';
import { taskApi } from '@/services/workflowService';
import { ApiClientError } from '@/services/apiClient';
import { useAuth } from '@/store/AuthContext';
import { formatShortDate, humanizeLabel, isPastDate } from '@/utils/format';
import type { TaskCategory, TaskStatus } from '@/types/api';
import { Avatar } from '@/components/ui/Avatar';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';
import { Modal } from '@/components/ui/Modal';
import { Input, Select } from '@/components/ui/Input';

export function Tasks() {
  const { hasAnyRole } = useAuth();
  const queryClient = useQueryClient();
  const canCreate = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER']);

  const [statusFilter, setStatusFilter] = useState<string>('');
  const [createOpen, setCreateOpen] = useState(false);
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [category, setCategory] = useState<TaskCategory>('HR');
  const [dueDate, setDueDate] = useState('');
  const [error, setError] = useState<string | null>(null);

  const tasksQuery = useQuery({
    queryKey: ['tasks', statusFilter],
    queryFn: () => taskApi.list({ status: (statusFilter || undefined) as TaskStatus | undefined }),
  });

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['tasks'] });
    queryClient.invalidateQueries({ queryKey: ['onboarding-workflows'] });
    queryClient.invalidateQueries({ queryKey: ['offboarding-workflows'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
  };

  const createMutation = useMutation({
    mutationFn: () =>
      taskApi.create({
        workflowType: 'GENERAL',
        title,
        description: description || undefined,
        category,
        mandatory: true,
        dueDate: dueDate || undefined,
      }),
    onSuccess: () => {
      setError(null);
      setCreateOpen(false);
      setTitle('');
      setDescription('');
      invalidate();
    },
    onError: (err) => setError(err instanceof ApiClientError ? err.message : 'Failed to create task'),
  });

  const completeMutation = useMutation({
    mutationFn: ({ id, version }: { id: string; version: number }) => taskApi.complete(id, version),
    onSuccess: () => {
      setError(null);
      invalidate();
    },
    onError: (err) => setError(err instanceof ApiClientError ? err.message : 'Failed to complete task'),
  });

  const tasks = tasksQuery.data ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Tasks</h1>
          <p className="text-sm text-slate-500">
            Assigned HR, IT, and manager action items across onboarding and offboarding.
          </p>
        </div>
        {canCreate && (
          <Button onClick={() => setCreateOpen(true)}>
            <Plus className="h-4 w-4" />
            New Task
          </Button>
        )}
      </div>

      <div className="flex flex-wrap gap-2">
        {[
          { label: 'All Tasks', value: '' },
          { label: 'Pending', value: 'PENDING' },
          { label: 'In Progress', value: 'IN_PROGRESS' },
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

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
          {error}
        </div>
      )}

      <Card className="overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-slate-100 bg-slate-50/80 text-xs text-slate-500">
              <tr>
                <th scope="col" className="px-5 py-3.5 font-medium">Task</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Employee</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Owner Team</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Due Date</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Status</th>
                <th scope="col" className="px-5 py-3.5 text-right font-medium">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {tasksQuery.isLoading ? (
                <tr>
                  <td colSpan={6} className="px-5 py-8 text-center text-slate-400">
                    Loading tasks...
                  </td>
                </tr>
              ) : tasks.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-5 py-8 text-center text-slate-400">
                    No tasks found.
                  </td>
                </tr>
              ) : (
                tasks.map((t) => {
                  const overdue = t.status !== 'COMPLETED' && t.status !== 'CANCELLED' && isPastDate(t.dueDate);
                  return (
                    <tr key={t.id} className="hover:bg-slate-50/60">
                      <td className="px-5 py-3.5">
                        <div className="font-medium text-slate-900">{t.title}</div>
                        <div className="text-xs text-slate-500">
                          {humanizeLabel(t.workflowType)}
                          {t.description ? ` · ${t.description}` : ''}
                        </div>
                      </td>
                      <td className="px-5 py-3.5">
                        <div className="flex items-center gap-2.5">
                          <Avatar name={t.employeeName ?? 'General'} size="sm" />
                          <span className="text-slate-700">{t.employeeName ?? 'General'}</span>
                        </div>
                      </td>
                      <td className="px-5 py-3.5">
                        <Badge tone="violet">{humanizeLabel(t.category)}</Badge>
                      </td>
                      <td className="px-5 py-3.5">
                        {overdue ? (
                          <span className="inline-flex items-center rounded-full bg-rose-50 px-2.5 py-0.5 text-xs font-medium text-rose-700">
                            Overdue · {formatShortDate(t.dueDate)}
                          </span>
                        ) : (
                          <span className="text-slate-600">{formatShortDate(t.dueDate)}</span>
                        )}
                      </td>
                      <td className="px-5 py-3.5">
                        <Badge tone={t.status === 'COMPLETED' ? 'emerald' : t.status === 'IN_PROGRESS' ? 'blue' : 'amber'}>
                          {humanizeLabel(t.status)}
                        </Badge>
                      </td>
                      <td className="px-5 py-3.5 text-right">
                        {t.status !== 'COMPLETED' && t.status !== 'CANCELLED' && (
                          <Button
                            size="sm"
                            variant="outline"
                            disabled={completeMutation.isPending}
                            onClick={() => completeMutation.mutate({ id: t.id, version: t.version })}
                          >
                            <CheckCircle2 className="h-3.5 w-3.5" />
                            Complete
                          </Button>
                        )}
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </Card>

      <Modal open={createOpen} onClose={() => setCreateOpen(false)} title="Create Task">
        <form
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label htmlFor="task-title" className="mb-1 block text-xs font-medium text-slate-700">
              Title *
            </label>
            <Input id="task-title" required value={title} onChange={(e) => setTitle(e.target.value)} />
          </div>
          <div>
            <label htmlFor="task-desc" className="mb-1 block text-xs font-medium text-slate-700">
              Description
            </label>
            <Input id="task-desc" value={description} onChange={(e) => setDescription(e.target.value)} />
          </div>
          <div className="grid grid-cols-2 gap-4">
            <div>
              <label htmlFor="task-cat" className="mb-1 block text-xs font-medium text-slate-700">
                Category *
              </label>
              <Select
                id="task-cat"
                value={category}
                onChange={(e) => setCategory(e.target.value as TaskCategory)}
              >
                <option value="HR">HR</option>
                <option value="IT">IT</option>
                <option value="MANAGER">Manager</option>
                <option value="DOCUMENT">Document</option>
                <option value="COMMUNICATION">Communication</option>
              </Select>
            </div>
            <div>
              <label htmlFor="task-due" className="mb-1 block text-xs font-medium text-slate-700">
                Due Date
              </label>
              <Input id="task-due" type="date" value={dueDate} onChange={(e) => setDueDate(e.target.value)} />
            </div>
          </div>
          <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
            <Button variant="outline" onClick={() => setCreateOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={createMutation.isPending}>
              {createMutation.isPending ? 'Creating...' : 'Create Task'}
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
