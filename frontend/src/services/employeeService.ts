import { apiFetch } from '@/services/apiClient';
import type { CreateEmployeeInput, Employee, PageResponse, UpdateEmployeeInput } from '@/types/api';

export const employeeService = {
  list: (params: {
    search?: string;
    departmentId?: string;
    status?: string;
    page?: number;
    size?: number;
  }) => {
    const qs = new URLSearchParams();
    if (params.search) qs.set('search', params.search);
    if (params.departmentId) qs.set('departmentId', params.departmentId);
    if (params.status) qs.set('status', params.status);
    qs.set('page', String(params.page ?? 0));
    qs.set('size', String(params.size ?? 20));
    return apiFetch<PageResponse<Employee>>(`/employees?${qs.toString()}`);
  },

  create: (input: CreateEmployeeInput) =>
    apiFetch<Employee>('/employees', {
      method: 'POST',
      body: JSON.stringify(input),
    }),

  update: (id: string, input: UpdateEmployeeInput) =>
    apiFetch<Employee>(`/employees/${id}`, {
      method: 'PUT',
      body: JSON.stringify(input),
    }),
};
