export interface ApiErrorDetail {
  code: string;
  message: string;
  fieldErrors?: Record<string, string>;
}

export interface ApiResponse<T> {
  success: boolean;
  data: T | null;
  error: ApiErrorDetail | null;
  timestamp: string;
}

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export type RoleName =
  | 'SUPER_ADMIN'
  | 'HR_ADMIN'
  | 'HR_MANAGER'
  | 'IT_ADMIN'
  | 'MANAGER'
  | 'EMPLOYEE';

export interface UserSummary {
  id: string;
  organizationId: string;
  organizationName: string;
  organizationSlug: string;
  email: string;
  fullName: string;
  roles: RoleName[];
}

export interface AuthPayload {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInMs: number;
  user: UserSummary;
}

export interface Department {
  id: string;
  name: string;
  code: string;
  description: string | null;
  headUserId: string | null;
  headUserName: string | null;
  employeeCount: number;
  createdAt: string;
}

export type EmployeeLifecycleStatus =
  | 'PRE_ONBOARDING'
  | 'ONBOARDING'
  | 'ACTIVE'
  | 'OFFBOARDING'
  | 'EXITED'
  | 'CANCELLED';

export type EmploymentType = 'FULL_TIME' | 'PART_TIME' | 'CONTRACT' | 'INTERN';

export interface Employee {
  id: string;
  employeeCode: string;
  fullName: string;
  email: string;
  phone: string | null;
  departmentId: string | null;
  departmentName: string | null;
  designation: string;
  reportingManagerId: string | null;
  reportingManagerName: string | null;
  joiningDate: string;
  employmentType: EmploymentType;
  location: string | null;
  lifecycleStatus: EmployeeLifecycleStatus;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateEmployeeInput {
  employeeCode: string;
  fullName: string;
  email: string;
  phone?: string;
  departmentId?: string;
  designation: string;
  reportingManagerId?: string;
  joiningDate: string;
  employmentType: EmploymentType;
  location?: string;
}

export interface UpdateEmployeeInput {
  fullName: string;
  email: string;
  phone?: string;
  departmentId?: string;
  designation: string;
  reportingManagerId?: string;
  joiningDate: string;
  employmentType: EmploymentType;
  location?: string;
  lifecycleStatus?: EmployeeLifecycleStatus;
  version: number;
}

export interface DashboardSummary {
  totalEmployees: number;
  totalDepartments: number;
  activeOnboarding: number;
  activeOffboarding: number;
  pendingApprovals: number;
  overdueTasks: number;
  agentExecutionsToday: number;
  headcountByDepartment: Array<{ department: string; count: number }>;
  lifecycleBreakdown: Array<{ status: string; count: number }>;
  recentEmployees: Array<{
    id: string;
    employeeCode: string;
    fullName: string;
    designation: string;
    departmentName: string;
    lifecycleStatus: EmployeeLifecycleStatus;
    updatedAt: string;
  }>;
}

export type OnboardingStatus =
  | 'DRAFT'
  | 'INITIATED'
  | 'IN_PROGRESS'
  | 'AWAITING_DOCUMENTS'
  | 'AWAITING_APPROVAL'
  | 'AWAITING_IT_SETUP'
  | 'READY_FOR_JOINING'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'FAILED';

export interface OnboardingWorkflow {
  id: string;
  employeeId: string;
  employeeCode: string;
  employeeName: string;
  departmentName: string | null;
  designation: string;
  status: OnboardingStatus;
  targetJoiningDate: string;
  progressPercent: number;
  startedAt: string | null;
  completedAt: string | null;
  version: number;
  createdAt: string;
}

export type OffboardingStatus =
  | 'INITIATED'
  | 'IN_PROGRESS'
  | 'MANAGER_CLEARANCE'
  | 'ASSET_RETURN_PENDING'
  | 'IT_CLEARANCE_PENDING'
  | 'HR_CLEARANCE_PENDING'
  | 'AWAITING_FINAL_APPROVAL'
  | 'COMPLETED'
  | 'CANCELLED';

export interface OffboardingWorkflow {
  id: string;
  employeeId: string;
  employeeCode: string;
  employeeName: string;
  departmentName: string | null;
  designation: string;
  status: OffboardingStatus;
  exitType: string;
  exitReason: string;
  resignationDate: string;
  lastWorkingDay: string;
  progressPercent: number;
  managerCleared: boolean;
  assetReturned: boolean;
  itCleared: boolean;
  hrCleared: boolean;
  startedAt: string | null;
  completedAt: string | null;
  version: number;
  createdAt: string;
}

export type WorkflowType = 'ONBOARDING' | 'OFFBOARDING' | 'GENERAL';
export type TaskCategory = 'HR' | 'IT' | 'MANAGER' | 'DOCUMENT' | 'COMMUNICATION';
export type TaskStatus = 'PENDING' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';

export interface WorkflowTask {
  id: string;
  workflowType: WorkflowType;
  workflowId: string | null;
  employeeId: string | null;
  employeeName: string | null;
  title: string;
  description: string | null;
  category: TaskCategory;
  mandatory: boolean;
  status: TaskStatus;
  dueDate: string | null;
  completedAt: string | null;
  completedBy: string | null;
  version: number;
  createdAt: string;
}

export type DocumentType =
  | 'GOVERNMENT_ID'
  | 'TAX_FORM'
  | 'OFFER_LETTER'
  | 'EDUCATION_CERTIFICATE'
  | 'BANK_DETAILS'
  | 'RELIEVING_LETTER'
  | 'OTHER';

export type DocumentStatus = 'UPLOADED' | 'UNDER_REVIEW' | 'VERIFIED' | 'REJECTED' | 'OVERRIDDEN';

export interface EmployeeDocument {
  id: string;
  employeeId: string;
  employeeName: string;
  employeeCode: string;
  documentType: DocumentType;
  fileName: string;
  mimeType: string;
  fileSizeBytes: number;
  sha256Checksum: string;
  status: DocumentStatus;
  notes: string | null;
  reviewedBy: string | null;
  reviewedAt: string | null;
  version: number;
  createdAt: string;
}

export type ApprovalActionType =
  | 'OFFBOARDING_ACCOUNT_DEACTIVATION'
  | 'OFFBOARDING_FINAL_CLEARANCE'
  | 'DOCUMENT_STATUS_OVERRIDE'
  | 'EMPLOYEE_STATUS_OVERRIDE'
  | 'EXTERNAL_EMAIL_SEND';

export type ApprovalStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED' | 'EXPIRED';

export interface Approval {
  id: string;
  actionType: ApprovalActionType;
  targetEntityType: string;
  targetEntityId: string;
  workflowType: string | null;
  workflowId: string | null;
  status: ApprovalStatus;
  requestedBy: string;
  approvingUserId: string | null;
  reason: string;
  decisionNotes: string | null;
  payloadJson: string | null;
  executionResultJson: string | null;
  requestedAt: string;
  decidedAt: string | null;
  expiresAt: string | null;
  version: number;
}

export type AgentExecutionStatus =
  | 'QUEUED'
  | 'RUNNING'
  | 'AWAITING_APPROVAL'
  | 'COMPLETED'
  | 'FAILED'
  | 'CANCELLED';

export type ToolCallStatus = 'SUCCESS' | 'FAILED' | 'TIMEOUT' | 'BLOCKED_BY_APPROVAL';

export interface AgentDescriptor {
  name: string;
  role: string;
  capabilities: string[];
  successfulExecutions: number;
  failedExecutions: number;
}

export interface AgentExecution {
  id: string;
  agentName: string;
  initiatedByUserId: string;
  originalRequest: string;
  executionPlanJson: string | null;
  currentStep: string | null;
  status: AgentExecutionStatus;
  approvalId: string | null;
  summary: string | null;
  errorMessage: string | null;
  startedAt: string;
  completedAt: string | null;
  version: number;
}

export interface AgentToolCall {
  id: string;
  executionId: string;
  agentName: string;
  mcpServer: string;
  toolName: string;
  argumentsRedactedJson: string | null;
  resultSummaryJson: string | null;
  status: ToolCallStatus;
  idempotencyKey: string | null;
  durationMs: number;
  calledAt: string;
}

export interface ChatSession {
  id: string;
  title: string;
  lastMessageAt: string;
}

export interface ChatMessage {
  id: string;
  senderRole: 'USER' | 'ASSISTANT' | 'SYSTEM';
  content: string;
  executionId: string | null;
  createdAt: string;
}

export interface ChatResponse {
  session: ChatSession;
  userMessage: ChatMessage;
  assistantMessage: ChatMessage;
  execution: AgentExecution;
  toolCalls: AgentToolCall[];
}

export interface IntegrationConfig {
  id: string;
  providerType: string;
  providerName: string;
  mode: string;
  enabled: boolean;
  credentialsConfigured: boolean;
  updatedAt: string;
}

export interface OnboardingAnalytics {
  total: number;
  averageProgressPercent: number;
  byStatus: Array<{ status: string; count: number }>;
}

export interface OffboardingAnalytics {
  total: number;
  managerClearedCount: number;
  assetReturnedCount: number;
  itClearedCount: number;
  hrClearedCount: number;
  byStatus: Array<{ status: string; count: number }>;
}

export interface AgentActivityAnalytics {
  totalExecutions: number;
  byStatus: Array<{ status: string; count: number }>;
  agents: AgentDescriptor[];
}

export interface DashboardInsights {
  completedOnboardingCount: number;
  averageOnboardingProgress: number;
  agentSuccessRatePercent: number;
  taskStats: Array<{ label: string; count: number }>;
  monthlyHiringTrends: Array<{ month: string; hires: number }>;
  recentActivities: Array<{
    id: string;
    actorType: string;
    action: string;
    entityType: string;
    detailsJson: string;
    createdAt: string;
  }>;
}

export interface NotificationItem {
  id: string;
  title: string;
  message: string;
  severity: string;
  read: boolean;
  linkUrl: string | null;
  createdAt: string;
}

export interface SystemConnectionStatus {
  component: string;
  status: 'CONNECTED' | 'NOT_CONNECTED';
  detail: string;
}
