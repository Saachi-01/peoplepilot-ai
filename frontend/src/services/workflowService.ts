import { apiFetch, getStoredAuth } from '@/services/apiClient';
import type {
  AgentDescriptor,
  AgentExecution,
  AgentToolCall,
  Approval,
  ApprovalActionType,
  ApprovalStatus,
  ChatMessage,
  ChatResponse,
  ChatSession,
  DocumentStatus,
  DocumentType,
  EmployeeDocument,
  IntegrationConfig,
  NotificationItem,
  OffboardingStatus,
  OffboardingWorkflow,
  OnboardingStatus,
  OnboardingWorkflow,
  SystemConnectionStatus,
  TaskCategory,
  TaskStatus,
  WorkflowTask,
  WorkflowType,
} from '@/types/api';

const API_BASE = import.meta.env.VITE_API_BASE_URL ?? '/api';

export const onboardingApi = {
  list: () => apiFetch<OnboardingWorkflow[]>('/onboarding'),
  create: (input: { employeeId: string; targetJoiningDate?: string }) =>
    apiFetch<OnboardingWorkflow>('/onboarding', { method: 'POST', body: JSON.stringify(input) }),
  start: (id: string, version: number) =>
    apiFetch<OnboardingWorkflow>(`/onboarding/${id}/start`, {
      method: 'POST',
      body: JSON.stringify({ version }),
    }),
  transition: (id: string, targetStatus: OnboardingStatus, version: number) =>
    apiFetch<OnboardingWorkflow>(`/onboarding/${id}/transition`, {
      method: 'POST',
      body: JSON.stringify({ targetStatus, version }),
    }),
  tasks: (id: string) => apiFetch<WorkflowTask[]>(`/onboarding/${id}/tasks`),
};

export const offboardingApi = {
  list: () => apiFetch<OffboardingWorkflow[]>('/offboarding'),
  create: (input: {
    employeeId: string;
    exitType: string;
    exitReason: string;
    resignationDate: string;
    lastWorkingDay: string;
  }) =>
    apiFetch<OffboardingWorkflow>('/offboarding', { method: 'POST', body: JSON.stringify(input) }),
  start: (id: string, version: number) =>
    apiFetch<OffboardingWorkflow>(`/offboarding/${id}/start`, {
      method: 'POST',
      body: JSON.stringify({ version }),
    }),
  transition: (
    id: string,
    input: {
      targetStatus: OffboardingStatus;
      version: number;
      managerCleared?: boolean;
      assetReturned?: boolean;
      itCleared?: boolean;
      hrCleared?: boolean;
    }
  ) =>
    apiFetch<OffboardingWorkflow>(`/offboarding/${id}/transition`, {
      method: 'POST',
      body: JSON.stringify(input),
    }),
};

export const taskApi = {
  list: (params?: { workflowType?: WorkflowType; status?: TaskStatus }) => {
    const qs = new URLSearchParams();
    if (params?.workflowType) qs.set('workflowType', params.workflowType);
    if (params?.status) qs.set('status', params.status);
    const suffix = qs.toString() ? `?${qs.toString()}` : '';
    return apiFetch<WorkflowTask[]>(`/tasks${suffix}`);
  },
  create: (input: {
    workflowType: WorkflowType;
    employeeId?: string;
    title: string;
    description?: string;
    category: TaskCategory;
    mandatory: boolean;
    dueDate?: string;
  }) => apiFetch<WorkflowTask>('/tasks', { method: 'POST', body: JSON.stringify(input) }),
  complete: (id: string, version: number) =>
    apiFetch<WorkflowTask>(`/tasks/${id}/complete`, {
      method: 'POST',
      body: JSON.stringify({ version }),
    }),
};

export const documentApi = {
  list: () => apiFetch<EmployeeDocument[]>('/documents'),
  upload: (employeeId: string, documentType: DocumentType, file: File) => {
    const formData = new FormData();
    formData.append('employeeId', employeeId);
    formData.append('documentType', documentType);
    formData.append('file', file);
    return apiFetch<EmployeeDocument>('/documents/upload', {
      method: 'POST',
      body: formData,
    });
  },
  review: (id: string, newStatus: DocumentStatus, version: number, notes?: string) =>
    apiFetch<EmployeeDocument>(`/documents/${id}/review`, {
      method: 'POST',
      body: JSON.stringify({ newStatus, version, notes }),
    }),
  overrideStatus: (id: string, newStatus: DocumentStatus, version: number, notes?: string) =>
    apiFetch<EmployeeDocument>(`/documents/${id}/override-status`, {
      method: 'POST',
      body: JSON.stringify({ newStatus, version, notes }),
    }),
  downloadBlob: async (id: string, fileName: string) => {
    const auth = getStoredAuth();
    const res = await fetch(`${API_BASE}/documents/${id}/download`, {
      headers: auth?.accessToken ? { Authorization: `Bearer ${auth.accessToken}` } : {},
    });
    if (!res.ok) {
      throw new Error(`Failed to download document (${res.status})`);
    }
    const blob = await res.blob();
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = fileName;
    link.click();
    URL.revokeObjectURL(url);
  },
};

export const approvalApi = {
  list: (status?: ApprovalStatus) =>
    apiFetch<Approval[]>(status ? `/approvals?status=${status}` : '/approvals'),
  create: (input: {
    actionType: ApprovalActionType;
    targetEntityType: string;
    targetEntityId: string;
    reason: string;
  }) => apiFetch<Approval>('/approvals', { method: 'POST', body: JSON.stringify(input) }),
  approve: (id: string, version: number, decisionNotes?: string) =>
    apiFetch<Approval>(`/approvals/${id}/approve`, {
      method: 'POST',
      body: JSON.stringify({ version, decisionNotes }),
    }),
  reject: (id: string, version: number, decisionNotes?: string) =>
    apiFetch<Approval>(`/approvals/${id}/reject`, {
      method: 'POST',
      body: JSON.stringify({ version, decisionNotes }),
    }),
};

export const aiApi = {
  chat: (input: { sessionId?: string; message: string }) =>
    apiFetch<ChatResponse>('/ai/chat', {
      method: 'POST',
      body: JSON.stringify(input),
    }),
  listSessions: () => apiFetch<ChatSession[]>('/ai/sessions'),
  getSessionMessages: (sessionId: string) =>
    apiFetch<ChatMessage[]>(`/ai/sessions/${sessionId}/messages`),
  listAgents: () => apiFetch<AgentDescriptor[]>('/ai/agents'),
  listExecutions: () => apiFetch<AgentExecution[]>('/ai/executions'),
  getExecution: (id: string) => apiFetch<AgentExecution>(`/ai/executions/${id}`),
  getExecutionTools: (id: string) => apiFetch<AgentToolCall[]>(`/ai/executions/${id}/tools`),
  ingestKnowledge: (input: {
    title: string;
    category: string;
    sourceFile?: string;
    content: string;
  }) => apiFetch('/ai/knowledge', { method: 'POST', body: JSON.stringify(input) }),
};

export const integrationsApi = {
  list: () => apiFetch<IntegrationConfig[]>('/integrations'),
  systemHealth: () => apiFetch<SystemConnectionStatus[]>('/integrations/system-health'),
  update: (providerType: string, input: { providerName: string; mode: string; enabled: boolean }) =>
    apiFetch<IntegrationConfig>(`/integrations/${providerType}`, {
      method: 'PUT',
      body: JSON.stringify(input),
    }),
};

export const notificationsApi = {
  list: () => apiFetch<NotificationItem[]>('/notifications'),
  markRead: (id: string) =>
    apiFetch<void>(`/notifications/${id}/read`, { method: 'POST' }),
};
