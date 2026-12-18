import { apiFetch } from '@/services/apiClient';
import type { Department } from '@/types/api';

export const departmentService = {
  list: () => apiFetch<Department[]>('/departments'),

  create: (input: { name: string; code: string; description?: string }) =>
    apiFetch<Department>('/departments', {
      method: 'POST',
      body: JSON.stringify(input),
    }),
};
