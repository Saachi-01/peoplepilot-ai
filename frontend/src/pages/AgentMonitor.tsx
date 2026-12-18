import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Activity, Bot, CheckCircle2, Clock, Wrench, XCircle } from 'lucide-react';
import { aiApi } from '@/services/workflowService';
import { formatShortDateTime, humanizeLabel } from '@/utils/format';
import type { AgentExecution } from '@/types/api';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';

function statusTone(status: AgentExecution['status']) {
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

export function AgentMonitor() {
  const [selectedId, setSelectedId] = useState<string | null>(null);

  const agentsQuery = useQuery({
    queryKey: ['ai-agents'],
    queryFn: aiApi.listAgents,
  });

  const executionsQuery = useQuery({
    queryKey: ['ai-executions'],
    queryFn: aiApi.listExecutions,
  });

  const agents = agentsQuery.data ?? [];
  const executions = executionsQuery.data ?? [];
  const selectedExecution = executions.find((e) => e.id === selectedId) ?? executions[0] ?? null;

  const toolsQuery = useQuery({
    queryKey: ['ai-execution-tools', selectedExecution?.id],
    queryFn: () => aiApi.getExecutionTools(selectedExecution!.id),
    enabled: Boolean(selectedExecution?.id),
  });

  const tools = toolsQuery.data ?? [];

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Agent Execution Monitor</h1>
        <p className="text-sm text-slate-500">
          Live observability for AI agents, MCP tool invocations, and approval checkpoints.
        </p>
      </div>

      <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-4">
        {agents.map((agent) => (
          <Card key={agent.name}>
            <CardContent className="p-4 space-y-2.5">
              <div className="flex items-center justify-between gap-2">
                <span className="inline-flex items-center gap-1.5 text-xs font-bold text-slate-900">
                  <Bot className="h-4 w-4 text-violet-600" />
                  {humanizeLabel(agent.name)}
                </span>
                <Badge tone="blue">{agent.role}</Badge>
              </div>
              <div className="flex flex-wrap gap-1">
                {agent.capabilities.map((cap) => (
                  <span key={cap} className="rounded bg-slate-100 px-1.5 py-0.5 text-[10px] text-slate-600">
                    {cap}
                  </span>
                ))}
              </div>
              <div className="flex items-center justify-between border-t border-slate-100 pt-2 text-xs">
                <span className="inline-flex items-center gap-1 text-emerald-700 font-medium">
                  <CheckCircle2 className="h-3.5 w-3.5" />
                  {agent.successfulExecutions} OK
                </span>
                <span className="inline-flex items-center gap-1 text-rose-700 font-medium">
                  <XCircle className="h-3.5 w-3.5" />
                  {agent.failedExecutions} Failed
                </span>
              </div>
            </CardContent>
          </Card>
        ))}
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        <Card className="lg:col-span-6 overflow-hidden">
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Activity className="h-4 w-4 text-blue-600" />
              Recent Agent Executions ({executions.length})
            </CardTitle>
          </CardHeader>
          <CardContent className="p-0">
            <div className="divide-y divide-slate-100 max-h-[460px] overflow-y-auto">
              {executionsQuery.isLoading ? (
                <p className="p-6 text-sm text-slate-400">Loading executions...</p>
              ) : executions.length === 0 ? (
                <p className="p-6 text-sm text-slate-400">
                  No executions recorded yet. Run a request in AI Copilot to inspect live traces.
                </p>
              ) : (
                executions.map((exec) => (
                  <button
                    key={exec.id}
                    type="button"
                    onClick={() => setSelectedId(exec.id)}
                    className={`w-full px-5 py-3.5 text-left transition-colors ${
                      selectedExecution?.id === exec.id ? 'bg-blue-50/70' : 'hover:bg-slate-50'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-xs font-semibold text-slate-900">
                        {humanizeLabel(exec.agentName)}
                      </span>
                      <Badge tone={statusTone(exec.status)}>{humanizeLabel(exec.status)}</Badge>
                    </div>
                    <p className="mt-1 line-clamp-2 text-xs text-slate-700">{exec.originalRequest}</p>
                    <div className="mt-1.5 flex items-center gap-2 text-[11px] text-slate-400">
                      <span>{exec.currentStep ?? 'Completed'}</span>
                      <span>·</span>
                      <span>{formatShortDateTime(exec.startedAt)}</span>
                    </div>
                  </button>
                ))
              )}
            </div>
          </CardContent>
        </Card>

        <Card className="lg:col-span-6">
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Wrench className="h-4 w-4 text-violet-600" />
              Execution Timeline & Tool History
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            {!selectedExecution ? (
              <p className="py-8 text-center text-xs text-slate-400">Select an execution to inspect its timeline.</p>
            ) : (
              <>
                <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3.5 text-xs space-y-1">
                  <div className="font-mono text-[11px] text-slate-400">
                    Run #{selectedExecution.id.slice(0, 8)}
                  </div>
                  <div className="font-medium text-slate-900">
                    {selectedExecution.summary ?? selectedExecution.errorMessage ?? 'Running...'}
                  </div>
                </div>

                <ol className="relative border-l border-slate-200 ml-3 space-y-4 pl-5">
                  <li>
                    <span className="absolute -left-1.5 h-3 w-3 rounded-full bg-blue-600" />
                    <div className="text-xs font-semibold text-slate-900">Request Received</div>
                    <div className="text-[11px] text-slate-500">
                      {formatShortDateTime(selectedExecution.startedAt)}
                    </div>
                  </li>
                  <li>
                    <span className="absolute -left-1.5 h-3 w-3 rounded-full bg-violet-600" />
                    <div className="text-xs font-semibold text-slate-900">
                      {humanizeLabel(selectedExecution.agentName)} Activated
                    </div>
                    <div className="text-[11px] text-slate-500">
                      {selectedExecution.currentStep ?? 'Executing steps'}
                    </div>
                  </li>
                  {tools.map((t) => (
                    <li key={t.id}>
                      <span
                        className={`absolute -left-1.5 h-3 w-3 rounded-full ${
                          t.status === 'SUCCESS'
                            ? 'bg-emerald-500'
                            : t.status === 'BLOCKED_BY_APPROVAL'
                              ? 'bg-amber-500'
                              : 'bg-rose-500'
                        }`}
                      />
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-mono text-xs font-semibold text-slate-900">{t.toolName}</span>
                        <Badge tone={t.status === 'SUCCESS' ? 'emerald' : t.status === 'BLOCKED_BY_APPROVAL' ? 'amber' : 'rose'}>
                          {humanizeLabel(t.status)}
                        </Badge>
                      </div>
                      <div className="text-[11px] text-slate-500">
                        {humanizeLabel(t.agentName)} via {t.mcpServer} ·{' '}
                        <span className="inline-flex items-center gap-0.5">
                          <Clock className="h-3 w-3" />
                          {t.durationMs}ms
                        </span>
                      </div>
                    </li>
                  ))}
                  {selectedExecution.completedAt && (
                    <li>
                      <span className="absolute -left-1.5 h-3 w-3 rounded-full bg-slate-800" />
                      <div className="text-xs font-semibold text-slate-900">
                        Finished ({humanizeLabel(selectedExecution.status)})
                      </div>
                      <div className="text-[11px] text-slate-500">
                        {formatShortDateTime(selectedExecution.completedAt)}
                      </div>
                    </li>
                  )}
                </ol>
              </>
            )}
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
