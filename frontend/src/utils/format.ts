const LABEL_OVERRIDES: Record<string, string> = {
  HR_ADMIN: 'HR Admin',
  HR_MANAGER: 'HR Manager',
  IT_ADMIN: 'IT Admin',
  SUPER_ADMIN: 'Super Admin',
  MANAGER: 'Manager',
  EMPLOYEE: 'Employee',
  HR_SUPERVISOR_AGENT: 'HR Supervisor',
  ONBOARDING_AGENT: 'Onboarding Agent',
  OFFBOARDING_AGENT: 'Offboarding Agent',
  DOCUMENT_AGENT: 'Document Agent',
  IT_OPERATIONS_AGENT: 'IT Operations Agent',
  COMMUNICATION_AGENT: 'Communication Agent',
  HR_KNOWLEDGE_AGENT: 'HR Knowledge Agent',
  OFFBOARDING_ACCOUNT_DEACTIVATION: 'Account Deactivation',
  OFFBOARDING_FINAL_CLEARANCE: 'Final Exit Clearance',
  DOCUMENT_STATUS_OVERRIDE: 'Document Status Override',
  EMPLOYEE_STATUS_OVERRIDE: 'Employee Status Override',
  EXTERNAL_EMAIL_SEND: 'External Email Approval',
  GOVERNMENT_ID: 'Government ID',
  TAX_FORM: 'Tax Form',
  OFFER_LETTER: 'Offer Letter',
  EDUCATION_CERTIFICATE: 'Education Certificate',
  BANK_DETAILS: 'Bank Details',
  RELIEVING_LETTER: 'Relieving Letter',
  PRE_ONBOARDING: 'Pre-Onboarding',
  IT_CLEARANCE_PENDING: 'IT Clearance Pending',
  HR_CLEARANCE_PENDING: 'HR Clearance Pending',
  AWAITING_FINAL_APPROVAL: 'Awaiting Final Approval',
  AWAITING_DOCUMENTS: 'Awaiting Documents',
  AWAITING_IT_SETUP: 'Awaiting IT Setup',
  AWAITING_APPROVAL: 'Awaiting Approval',
  BLOCKED_BY_APPROVAL: 'Approval Required',
  MOCK_DEMO: 'Demo Adapter',
};

/**
 * Formats enum codes (e.g. IN_PROGRESS, HR_ADMIN) into natural UI labels.
 */
export function humanizeLabel(value?: string | null): string {
  if (!value) return '—';
  if (LABEL_OVERRIDES[value]) return LABEL_OVERRIDES[value];
  return value
    .toLowerCase()
    .split('_')
    .map((part) => {
      if (part === 'hr' || part === 'it' || part === 'ai' || part === 'id') {
        return part.toUpperCase();
      }
      return part.charAt(0).toUpperCase() + part.slice(1);
    })
    .join(' ');
}

export function formatShortDate(value?: string | null): string {
  if (!value) return '—';
  const parsed = new Date(value.length === 10 ? `${value}T00:00:00` : value);
  if (Number.isNaN(parsed.getTime())) return value;
  return parsed.toLocaleDateString(undefined, {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  });
}

export function formatShortDateTime(value?: string | null): string {
  if (!value) return '—';
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return value;
  return parsed.toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  });
}

export function formatFileSize(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '1 KB';
  if (bytes < 1024) return `${bytes} B`;
  const kb = bytes / 1024;
  if (kb < 1024) return `${Math.round(kb)} KB`;
  return `${(kb / 1024).toFixed(1)} MB`;
}

export function isPastDate(dateStr?: string | null): boolean {
  if (!dateStr) return false;
  const today = new Date().toISOString().slice(0, 10);
  return dateStr.slice(0, 10) < today;
}
