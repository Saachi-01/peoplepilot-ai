import { apiFetch } from '@/services/apiClient';
import type {
  AgentActivityAnalytics,
  DashboardInsights,
  DashboardSummary,
  OffboardingAnalytics,
  OnboardingAnalytics,
} from '@/types/api';

export const dashboardService = {
  getSummary: () => apiFetch<DashboardSummary>('/dashboard/summary'),
  getInsights: () => apiFetch<DashboardInsights>('/dashboard/insights'),
  getOnboardingAnalytics: () => apiFetch<OnboardingAnalytics>('/dashboard/onboarding'),
  getOffboardingAnalytics: () => apiFetch<OffboardingAnalytics>('/dashboard/offboarding'),
  getAgentActivity: () => apiFetch<AgentActivityAnalytics>('/dashboard/agent-activity'),
};
