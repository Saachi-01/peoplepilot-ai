import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Building2, Edit3, MapPin, Plus, Search } from 'lucide-react';
import { employeeService } from '@/services/employeeService';
import { departmentService } from '@/services/departmentService';
import { ApiClientError } from '@/services/apiClient';
import { useAuth } from '@/store/AuthContext';
import { formatShortDate, humanizeLabel } from '@/utils/format';
import type { CreateEmployeeInput, Employee, UpdateEmployeeInput } from '@/types/api';
import { Avatar } from '@/components/ui/Avatar';
import { Button } from '@/components/ui/Button';
import { Input, Select } from '@/components/ui/Input';
import { Badge } from '@/components/ui/Badge';
import { Card } from '@/components/ui/Card';
import { EmployeeFormModal } from '@/components/employees/EmployeeFormModal';
import { DepartmentModal } from '@/components/employees/DepartmentModal';

function statusTone(status: Employee['lifecycleStatus']) {
  switch (status) {
    case 'ACTIVE':
      return 'emerald';
    case 'ONBOARDING':
    case 'PRE_ONBOARDING':
      return 'blue';
    case 'OFFBOARDING':
      return 'amber';
    case 'EXITED':
    case 'CANCELLED':
      return 'rose';
    default:
      return 'neutral';
  }
}

export function Employees() {
  const { hasAnyRole } = useAuth();
  const queryClient = useQueryClient();
  const canManageEmployees = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER']);

  const [search, setSearch] = useState('');
  const [departmentId, setDepartmentId] = useState('');
  const [statusFilter, setStatusFilter] = useState('');

  const [empModalOpen, setEmpModalOpen] = useState(false);
  const [editingEmployee, setEditingEmployee] = useState<Employee | null>(null);
  const [empFormError, setEmpFormError] = useState<string | null>(null);

  const [deptModalOpen, setDeptModalOpen] = useState(false);
  const [deptFormError, setDeptFormError] = useState<string | null>(null);

  const employeesQuery = useQuery({
    queryKey: ['employees', search, departmentId, statusFilter],
    queryFn: () =>
      employeeService.list({
        search: search || undefined,
        departmentId: departmentId || undefined,
        status: statusFilter || undefined,
        size: 50,
      }),
  });

  const departmentsQuery = useQuery({
    queryKey: ['departments'],
    queryFn: departmentService.list,
  });

  const createEmployeeMutation = useMutation({
    mutationFn: (input: CreateEmployeeInput) => employeeService.create(input),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['employees'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
      queryClient.invalidateQueries({ queryKey: ['departments'] });
      setEmpModalOpen(false);
      setEmpFormError(null);
    },
    onError: (err) => {
      setEmpFormError(err instanceof ApiClientError ? err.message : 'Failed to create employee');
    },
  });

  const updateEmployeeMutation = useMutation({
    mutationFn: ({ id, input }: { id: string; input: UpdateEmployeeInput }) =>
      employeeService.update(id, input),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['employees'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
      setEmpModalOpen(false);
      setEditingEmployee(null);
      setEmpFormError(null);
    },
    onError: (err) => {
      setEmpFormError(err instanceof ApiClientError ? err.message : 'Failed to update employee');
    },
  });

  const createDepartmentMutation = useMutation({
    mutationFn: (input: { name: string; code: string; description?: string }) =>
      departmentService.create(input),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['departments'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
      setDeptModalOpen(false);
      setDeptFormError(null);
    },
    onError: (err) => {
      setDeptFormError(err instanceof ApiClientError ? err.message : 'Failed to create department');
    },
  });

  const employees = employeesQuery.data?.items ?? [];
  const departments = departmentsQuery.data ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">People Directory</h1>
          <p className="text-sm text-slate-500">
            Browse team members, reporting managers, departments, and lifecycle stage.
          </p>
        </div>

        {canManageEmployees && (
          <div className="flex flex-wrap gap-2">
            <Button
              variant="outline"
              onClick={() => {
                setDeptFormError(null);
                setDeptModalOpen(true);
              }}
            >
              <Building2 className="h-4 w-4" />
              Add Department
            </Button>
            <Button
              onClick={() => {
                setEditingEmployee(null);
                setEmpFormError(null);
                setEmpModalOpen(true);
              }}
            >
              <Plus className="h-4 w-4" />
              Add Employee
            </Button>
          </div>
        )}
      </div>

      {departments.length > 0 && (
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setDepartmentId('')}
            className={`rounded-full px-3 py-1.5 text-xs font-medium transition-colors ${
              departmentId === ''
                ? 'bg-slate-900 text-white'
                : 'border border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
            }`}
          >
            All Teams
          </button>
          {departments.map((d) => (
            <button
              key={d.id}
              type="button"
              onClick={() => setDepartmentId(d.id === departmentId ? '' : d.id)}
              className={`rounded-full px-3 py-1.5 text-xs font-medium transition-colors ${
                departmentId === d.id
                  ? 'bg-blue-600 text-white'
                  : 'border border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
              }`}
            >
              {d.name} ({d.employeeCount})
            </button>
          ))}
        </div>
      )}

      <Card className="p-4">
        <div className="grid grid-cols-1 gap-3 md:grid-cols-3">
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <Input
              aria-label="Search employees"
              placeholder="Search name, email, code, role..."
              className="pl-9"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>

          <Select
            aria-label="Filter by department"
            value={departmentId}
            onChange={(e) => setDepartmentId(e.target.value)}
          >
            <option value="">All Departments</option>
            {departments.map((d) => (
              <option key={d.id} value={d.id}>
                {d.name} ({d.employeeCount})
              </option>
            ))}
          </Select>

          <Select
            aria-label="Filter by lifecycle status"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
          >
            <option value="">All Statuses</option>
            <option value="PRE_ONBOARDING">Pre-Onboarding</option>
            <option value="ONBOARDING">Onboarding</option>
            <option value="ACTIVE">Active</option>
            <option value="OFFBOARDING">Offboarding</option>
            <option value="EXITED">Exited</option>
          </Select>
        </div>
      </Card>

      <Card className="overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-slate-100 bg-slate-50/80 text-xs text-slate-500">
              <tr>
                <th scope="col" className="px-5 py-3.5 font-medium">Employee</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Team & Manager</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Role & Location</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Joining Date</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Status</th>
                {canManageEmployees && (
                  <th scope="col" className="px-5 py-3.5 text-right font-medium">Actions</th>
                )}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {employeesQuery.isLoading ? (
                <tr>
                  <td colSpan={6} className="px-5 py-8 text-center text-slate-400">
                    Loading employees...
                  </td>
                </tr>
              ) : employees.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-5 py-8 text-center text-slate-400">
                    No employees match the current filters.
                  </td>
                </tr>
              ) : (
                employees.map((emp) => (
                  <tr key={emp.id} className="hover:bg-slate-50/60">
                    <td className="px-5 py-3.5">
                      <div className="flex items-center gap-3">
                        <Avatar name={emp.fullName} />
                        <div>
                          <div className="font-medium text-slate-900">{emp.fullName}</div>
                          <div className="text-xs text-slate-500">
                            <span className="font-mono">{emp.employeeCode}</span> · {emp.email}
                          </div>
                        </div>
                      </div>
                    </td>
                    <td className="px-5 py-3.5">
                      <div className="text-slate-800">{emp.departmentName ?? 'Unassigned'}</div>
                      <div className="text-xs text-slate-400">
                        {emp.reportingManagerName ? `Reports to ${emp.reportingManagerName}` : 'Department Lead'}
                      </div>
                    </td>
                    <td className="px-5 py-3.5 text-slate-600">
                      <div className="text-slate-800">{emp.designation}</div>
                      <div className="mt-0.5 inline-flex items-center gap-1 text-xs text-slate-400">
                        <MapPin className="h-3 w-3" />
                        {emp.location ?? humanizeLabel(emp.employmentType)}
                      </div>
                    </td>
                    <td className="px-5 py-3.5 text-slate-600">{formatShortDate(emp.joiningDate)}</td>
                    <td className="px-5 py-3.5">
                      <Badge tone={statusTone(emp.lifecycleStatus)}>
                        {humanizeLabel(emp.lifecycleStatus)}
                      </Badge>
                    </td>
                    {canManageEmployees && (
                      <td className="px-5 py-3.5 text-right">
                        <Button
                          variant="ghost"
                          size="sm"
                          onClick={() => {
                            setEditingEmployee(emp);
                            setEmpFormError(null);
                            setEmpModalOpen(true);
                          }}
                        >
                          <Edit3 className="h-3.5 w-3.5" />
                          Edit
                        </Button>
                      </td>
                    )}
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </Card>

      <EmployeeFormModal
        open={empModalOpen}
        onClose={() => {
          setEmpModalOpen(false);
          setEditingEmployee(null);
        }}
        departments={departments}
        managers={employees}
        editingEmployee={editingEmployee}
        onCreate={async (input) => {
          await createEmployeeMutation.mutateAsync(input);
        }}
        onUpdate={async (id, input) => {
          await updateEmployeeMutation.mutateAsync({ id, input });
        }}
        errorMessage={empFormError}
        isSubmitting={createEmployeeMutation.isPending || updateEmployeeMutation.isPending}
      />

      <DepartmentModal
        open={deptModalOpen}
        onClose={() => setDeptModalOpen(false)}
        onCreate={async (input) => {
          await createDepartmentMutation.mutateAsync(input);
        }}
        errorMessage={deptFormError}
        isSubmitting={createDepartmentMutation.isPending}
      />
    </div>
  );
}
