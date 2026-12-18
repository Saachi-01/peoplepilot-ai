import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Bot,
  Check,
  Clock,
  Cpu,
  MessageSquarePlus,
  Send,
  ShieldAlert,
  Sparkles,
  Wrench,
  X,
} from 'lucide-react';
import { aiApi, approvalApi } from '@/services/workflowService';
import { ApiClientError } from '@/services/apiClient';
import { useAuth } from '@/store/AuthContext';
import { formatShortDateTime, humanizeLabel } from '@/utils/format';
import type { AgentExecution, AgentToolCall, ChatMessage } from '@/types/api';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';
import { Input } from '@/components/ui/Input';
import { Modal } from '@/components/ui/Modal';

const SUGGESTED_COMMANDS = [
  'Show me employees whose onboarding is incomplete.',
  'Which employees are waiting for IT provisioning?',
  'Summarize all offboarding activities.',
  'Find overdue HR tasks and pending approvals.',
  'What is our annual leave and onboarding document policy?',
  'Start the offboarding workflow for employee EMP-105.',
];

function execTone(status: AgentExecution['status']) {
  switch (status) {
    case 'COMPLETED':
      return 'emerald';
    case 'AWAITING_APPROVAL':
      return 'amber';
    case 'FAILED':
    case 'CANCELLED':
      return 'rose';
    default:
      return 'blue';
  }
}

export function AICopilot() {
  const { hasAnyRole } = useAuth();
  const queryClient = useQueryClient();
  const canApprove = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN']);
  const canIngestPolicy = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER']);

  const [activeSessionId, setActiveSessionId] = useState<string | undefined>(undefined);
  const [startedNewChat, setStartedNewChat] = useState(false);
  const [inputText, setInputText] = useState('');
  const [activeExecution, setActiveExecution] = useState<AgentExecution | null>(null);
  const [activeTools, setActiveTools] = useState<AgentToolCall[]>([]);
  const [error, setError] = useState<string | null>(null);

  const [policyModalOpen, setPolicyModalOpen] = useState(false);
  const [policyTitle, setPolicyTitle] = useState('');
  const [policyCategory, setPolicyCategory] = useState('HR_POLICY');
  const [policyContent, setPolicyContent] = useState('');

  const sessionsQuery = useQuery({
    queryKey: ['ai-sessions'],
    queryFn: aiApi.listSessions,
  });

  const sessions = sessionsQuery.data ?? [];
  const effectiveSessionId = activeSessionId ?? (!startedNewChat ? sessions[0]?.id : undefined);

  const messagesQuery = useQuery({
    queryKey: ['ai-messages', effectiveSessionId],
    queryFn: () => aiApi.getSessionMessages(effectiveSessionId!),
    enabled: Boolean(effectiveSessionId),
  });

  const pendingApprovalsQuery = useQuery({
    queryKey: ['approvals', 'PENDING'],
    queryFn: () => approvalApi.list('PENDING'),
    enabled: canApprove && activeExecution?.status === 'AWAITING_APPROVAL',
  });

  const chatMutation = useMutation({
    mutationFn: (message: string) => aiApi.chat({ sessionId: effectiveSessionId, message }),
    onSuccess: (res) => {
      setError(null);
      setInputText('');
      setStartedNewChat(false);
      setActiveSessionId(res.session.id);
      setActiveExecution(res.execution);
      setActiveTools(res.toolCalls);
      queryClient.invalidateQueries({ queryKey: ['ai-sessions'] });
      queryClient.invalidateQueries({ queryKey: ['ai-messages', res.session.id] });
      queryClient.invalidateQueries({ queryKey: ['approvals'] });
      queryClient.invalidateQueries({ queryKey: ['employees'] });
      queryClient.invalidateQueries({ queryKey: ['onboarding-workflows'] });
      queryClient.invalidateQueries({ queryKey: ['offboarding-workflows'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
    },
    onError: (err) => {
      setError(err instanceof ApiClientError ? err.message : 'Copilot request failed');
    },
  });

  const approvalMutation = useMutation({
    mutationFn: ({ id, version, approve }: { id: string; version: number; approve: boolean }) =>
      approve
        ? approvalApi.approve(id, version, 'Approved via AI Copilot')
        : approvalApi.reject(id, version, 'Rejected via AI Copilot'),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['approvals'] });
      queryClient.invalidateQueries({ queryKey: ['offboarding-workflows'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
    },
    onError: (err) => setError(err instanceof ApiClientError ? err.message : 'Approval failed'),
  });

  const ingestMutation = useMutation({
    mutationFn: () =>
      aiApi.ingestKnowledge({
        title: policyTitle,
        category: policyCategory,
        content: policyContent,
      }),
    onSuccess: () => {
      setPolicyModalOpen(false);
      setPolicyTitle('');
      setPolicyContent('');
      setError(null);
    },
    onError: (err) => setError(err instanceof ApiClientError ? err.message : 'Failed to save policy'),
  });

  const inspectExecution = async (executionId: string) => {
    try {
      const [exec, tools] = await Promise.all([
        aiApi.getExecution(executionId),
        aiApi.getExecutionTools(executionId),
      ]);
      setActiveExecution(exec);
      setActiveTools(tools);
    } catch {
      // Ignore if execution belongs to another view
    }
  };

  const handleSend = (text?: string) => {
    const msg = (text ?? inputText).trim();
    if (!msg || chatMutation.isPending) return;
    chatMutation.mutate(msg);
  };

  const messages: ChatMessage[] = messagesQuery.data ?? [];
  const pendingApprovals = pendingApprovalsQuery.data ?? [];

  let parsedPlanSteps: string[] = [];
  if (activeExecution?.executionPlanJson) {
    try {
      const parsed = JSON.parse(activeExecution.executionPlanJson) as { steps?: string[] } | string[];
      parsedPlanSteps = Array.isArray(parsed) ? parsed : (parsed.steps ?? []);
    } catch {
      parsedPlanSteps = [];
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">AI HR Copilot</h1>
          <p className="text-sm text-slate-500">
            Run onboarding/offboarding commands, look up policies, and review tool executions.
          </p>
        </div>
        {canIngestPolicy && (
          <Button variant="outline" onClick={() => setPolicyModalOpen(true)}>
            <Sparkles className="h-4 w-4 text-violet-600" />
            Add HR Policy Doc
          </Button>
        )}
      </div>

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
          {error}
        </div>
      )}

      <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
        <Card className="xl:col-span-3 flex flex-col">
          <CardHeader className="flex flex-row items-center justify-between">
            <CardTitle>Conversations</CardTitle>
            <Button
              size="sm"
              variant="outline"
              onClick={() => {
                setStartedNewChat(true);
                setActiveSessionId(undefined);
                setActiveExecution(null);
                setActiveTools([]);
              }}
            >
              <MessageSquarePlus className="h-3.5 w-3.5" />
              New
            </Button>
          </CardHeader>
          <CardContent className="space-y-2 p-3 max-h-[540px] overflow-y-auto">
            {sessions.length === 0 ? (
              <p className="px-2 py-4 text-xs text-slate-400">No conversations yet.</p>
            ) : (
              sessions.map((s) => (
                <button
                  key={s.id}
                  type="button"
                  onClick={() => {
                    setStartedNewChat(false);
                    setActiveSessionId(s.id);
                  }}
                  className={`w-full rounded-lg px-3 py-2 text-left text-xs transition-colors ${
                    effectiveSessionId === s.id
                      ? 'bg-blue-50 text-blue-700 font-semibold'
                      : 'text-slate-700 hover:bg-slate-50'
                  }`}
                >
                  <div className="truncate">{s.title}</div>
                  <div className="mt-0.5 text-[10px] text-slate-400">
                    {formatShortDateTime(s.lastMessageAt)}
                  </div>
                </button>
              ))
            )}
          </CardContent>
        </Card>

        <Card className="xl:col-span-5 flex flex-col min-h-[560px]">
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Bot className="h-4 w-4 text-blue-600" />
              Copilot Workspace
            </CardTitle>
          </CardHeader>
          <CardContent className="flex flex-1 flex-col justify-between gap-4 p-4">
            <div className="flex-1 space-y-3 overflow-y-auto max-h-[380px] pr-1">
              {messages.length === 0 ? (
                <div className="space-y-3 py-4">
                  <p className="text-xs font-medium text-slate-500">Suggested HR Commands:</p>
                  <div className="flex flex-col gap-2">
                    {SUGGESTED_COMMANDS.map((cmd) => (
                      <button
                        key={cmd}
                        type="button"
                        onClick={() => handleSend(cmd)}
                        className="rounded-xl border border-slate-200 bg-slate-50/70 px-3 py-2 text-left text-xs text-slate-700 hover:border-blue-300 hover:bg-blue-50/40"
                      >
                        {cmd}
                      </button>
                    ))}
                  </div>
                </div>
              ) : (
                messages.map((m) => (
                  <div
                    key={m.id}
                    className={`rounded-xl px-4 py-3 text-sm ${
                      m.senderRole === 'USER'
                        ? 'ml-8 bg-blue-600 text-white'
                        : 'mr-4 border border-slate-200 bg-slate-50 text-slate-800'
                    }`}
                  >
                    <p className="whitespace-pre-wrap">{m.content}</p>
                    {m.executionId && (
                      <button
                        type="button"
                        onClick={() => inspectExecution(m.executionId!)}
                        className="mt-2 inline-flex items-center gap-1 text-[11px] font-medium text-blue-700 hover:underline"
                      >
                        <Cpu className="h-3 w-3" />
                        Inspect execution & tool calls
                      </button>
                    )}
                  </div>
                ))
              )}
            </div>

            <form
              onSubmit={(e) => {
                e.preventDefault();
                handleSend();
              }}
              className="flex gap-2 border-t border-slate-100 pt-3"
            >
              <Input
                aria-label="Ask PeoplePilot Copilot"
                placeholder="Ask a policy question or command an HR workflow..."
                value={inputText}
                onChange={(e) => setInputText(e.target.value)}
              />
              <Button type="submit" disabled={chatMutation.isPending || !inputText.trim()}>
                <Send className="h-4 w-4" />
                {chatMutation.isPending ? 'Running...' : 'Send'}
              </Button>
            </form>
          </CardContent>
        </Card>

        <Card className="xl:col-span-4 flex flex-col">
          <CardHeader>
            <CardTitle className="flex items-center justify-between">
              <span className="flex items-center gap-2">
                <Wrench className="h-4 w-4 text-violet-600" />
                Execution Inspector
              </span>
              {activeExecution && (
                <Badge tone={execTone(activeExecution.status)}>
                  {humanizeLabel(activeExecution.status)}
                </Badge>
              )}
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-4 overflow-y-auto max-h-[500px]">
            {!activeExecution ? (
              <p className="py-8 text-center text-xs text-slate-400">
                Send a command or click &ldquo;Inspect execution&rdquo; on a reply to view the agent timeline and tool calls.
              </p>
            ) : (
              <>
                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3 text-xs space-y-1">
                  <div className="font-semibold text-slate-900">{humanizeLabel(activeExecution.agentName)}</div>
                  <div className="text-slate-500">Step: {activeExecution.currentStep ?? 'Completed'}</div>
                  {parsedPlanSteps.length > 0 && (
                    <div className="mt-2 flex flex-wrap gap-1">
                      {parsedPlanSteps.map((step) => (
                        <Badge key={step} tone="violet" className="text-[10px]">
                          {step}
                        </Badge>
                      ))}
                    </div>
                  )}
                </div>

                {activeExecution.status === 'AWAITING_APPROVAL' && canApprove && pendingApprovals.length > 0 && (
                  <div className="space-y-2">
                    <div className="flex items-center gap-1.5 text-xs font-semibold text-amber-700">
                      <ShieldAlert className="h-3.5 w-3.5" />
                      Pending Human Approvals
                    </div>
                    {pendingApprovals.slice(0, 3).map((app) => (
                      <div key={app.id} className="rounded-xl border border-amber-200 bg-amber-50/60 p-3 space-y-2">
                        <div className="text-xs font-semibold text-slate-900">
                          {humanizeLabel(app.actionType)}
                        </div>
                        <div className="text-xs text-slate-600">{app.reason}</div>
                        <div className="flex gap-2">
                          <Button
                            size="sm"
                            onClick={() => approvalMutation.mutate({ id: app.id, version: app.version, approve: true })}
                          >
                            <Check className="h-3 w-3" />
                            Approve
                          </Button>
                          <Button
                            size="sm"
                            variant="danger"
                            onClick={() => approvalMutation.mutate({ id: app.id, version: app.version, approve: false })}
                          >
                            <X className="h-3 w-3" />
                            Reject
                          </Button>
                        </div>
                      </div>
                    ))}
                  </div>
                )}

                <div className="space-y-2">
                  <div className="text-xs font-semibold text-slate-700">
                    Tool Invocations ({activeTools.length})
                  </div>
                  {activeTools.length === 0 ? (
                    <p className="text-xs text-slate-400">No external tool invocations recorded.</p>
                  ) : (
                    activeTools.map((t) => (
                      <div key={t.id} className="rounded-xl border border-slate-200 p-3 text-xs space-y-1">
                        <div className="flex items-center justify-between gap-2">
                          <span className="font-mono font-semibold text-slate-900">{t.toolName}</span>
                          <Badge tone={t.status === 'SUCCESS' ? 'emerald' : t.status === 'BLOCKED_BY_APPROVAL' ? 'amber' : 'rose'}>
                            {humanizeLabel(t.status)}
                          </Badge>
                        </div>
                        <div className="flex items-center gap-2 text-[11px] text-slate-500">
                          <span>{humanizeLabel(t.agentName)}</span>
                          <span>·</span>
                          <span>{t.mcpServer}</span>
                          <span>·</span>
                          <span className="inline-flex items-center gap-0.5">
                            <Clock className="h-3 w-3" />
                            {t.durationMs}ms
                          </span>
                        </div>
                      </div>
                    ))
                  )}
                </div>
              </>
            )}
          </CardContent>
        </Card>
      </div>

      <Modal
        open={policyModalOpen}
        onClose={() => setPolicyModalOpen(false)}
        title="Add Approved HR Policy Document"
        description="Ingested text is grounded by the HR Knowledge Agent with source citations."
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            ingestMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label htmlFor="pol-title" className="mb-1 block text-xs font-medium text-slate-700">
              Policy Title *
            </label>
            <Input
              id="pol-title"
              required
              placeholder="Remote Work Policy"
              value={policyTitle}
              onChange={(e) => setPolicyTitle(e.target.value)}
            />
          </div>
          <div>
            <label htmlFor="pol-cat" className="mb-1 block text-xs font-medium text-slate-700">
              Category *
            </label>
            <Input
              id="pol-cat"
              required
              placeholder="REMOTE_WORK"
              value={policyCategory}
              onChange={(e) => setPolicyCategory(e.target.value)}
            />
          </div>
          <div>
            <label htmlFor="pol-content" className="mb-1 block text-xs font-medium text-slate-700">
              Policy Text *
            </label>
            <textarea
              id="pol-content"
              required
              rows={4}
              className="w-full rounded-lg border border-slate-200 p-3 text-sm text-slate-900 focus:border-blue-500 focus:outline-none focus:ring-2 focus:ring-blue-500/20"
              placeholder="Full-time employees may work remotely up to 3 days per week with manager coordination."
              value={policyContent}
              onChange={(e) => setPolicyContent(e.target.value)}
            />
          </div>
          <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
            <Button variant="outline" onClick={() => setPolicyModalOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={ingestMutation.isPending}>
              {ingestMutation.isPending ? 'Saving...' : 'Save Policy'}
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
