import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ArrowRight, ShieldCheck, Sparkles } from 'lucide-react';
import { useAuth } from '@/store/AuthContext';
import { ApiClientError } from '@/services/apiClient';
import { Button } from '@/components/ui/Button';
import { Input } from '@/components/ui/Input';

export function Login() {
  const { login, register } = useAuth();
  const navigate = useNavigate();

  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [organizationSlug, setOrganizationSlug] = useState('');
  const [organizationName, setOrganizationName] = useState('');
  const [fullName, setFullName] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const performLogin = async (targetEmail: string, targetPassword: string, targetSlug?: string) => {
    setError(null);
    setSubmitting(true);
    try {
      await login(targetEmail, targetPassword, targetSlug || undefined);
      navigate('/dashboard', { replace: true });
    } catch (err) {
      if (err instanceof ApiClientError) {
        setError(err.message);
      } else {
        setError('Unable to sign in. Please verify the backend service is running.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (mode === 'login') {
      await performLogin(email, password, organizationSlug || undefined);
      return;
    }

    setError(null);
    setSubmitting(true);
    try {
      await register({
        organizationName,
        organizationSlug,
        fullName,
        email,
        password,
      });
      navigate('/dashboard', { replace: true });
    } catch (err) {
      if (err instanceof ApiClientError) {
        setError(err.message);
      } else {
        setError('Unable to register organization. Please verify the backend service is running.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  const fillDemoUser = (demoEmail: string) => {
    setMode('login');
    setEmail(demoEmail);
    setPassword('DemoPass123!');
    setOrganizationSlug('nexora-demo');
    setError(null);
  };

  return (
    <div className="min-h-screen bg-gradient-to-br from-slate-50 via-blue-50/40 to-violet-50/40 flex items-center justify-center p-4">
      <div className="w-full max-w-md space-y-6">
        <div className="text-center">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-gradient-to-br from-blue-600 to-violet-600 text-lg font-bold text-white shadow-md shadow-blue-600/20">
            PP
          </div>
          <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900">PeoplePilot AI</h1>
          <p className="mt-1 text-sm text-slate-500">
            HR onboarding, offboarding, approvals, and AI workflows in one place
          </p>
        </div>

        <div className="rounded-2xl border border-slate-200/80 bg-white p-6 shadow-sm">
          <div
            role="tablist"
            aria-label="Authentication mode"
            className="mb-5 grid grid-cols-2 gap-1 rounded-xl bg-slate-100 p-1"
          >
            <button
              type="button"
              role="tab"
              aria-selected={mode === 'login'}
              onClick={() => {
                setMode('login');
                setError(null);
              }}
              className={`rounded-lg py-1.5 text-xs font-semibold transition-colors ${
                mode === 'login' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600'
              }`}
            >
              Sign In
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={mode === 'register'}
              onClick={() => {
                setMode('register');
                setError(null);
              }}
              className={`rounded-lg py-1.5 text-xs font-semibold transition-colors ${
                mode === 'register' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600'
              }`}
            >
              Register Org
            </button>
          </div>

          {error && (
            <div role="alert" className="mb-4 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
              {error}
            </div>
          )}

          {mode === 'register' && (
            <div className="mb-4 rounded-xl border border-blue-100 bg-blue-50/60 px-3 py-2.5 text-xs text-blue-800">
              New organizations start with a clean empty workspace. Want to explore pre-loaded sample data right away? Use{' '}
              <button
                type="button"
                className="font-semibold underline hover:text-blue-950"
                onClick={() => {
                  setMode('login');
                  setError(null);
                }}
              >
                Sign In
              </button>{' '}
              with the Acme Technologies demo workspace.
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            {mode === 'register' && (
              <>
                <div>
                  <label htmlFor="org-name" className="mb-1 block text-xs font-medium text-slate-700">
                    Organization Name *
                  </label>
                  <Input
                    id="org-name"
                    required
                    placeholder="Northstar Labs"
                    value={organizationName}
                    onChange={(e) => setOrganizationName(e.target.value)}
                  />
                </div>
                <div>
                  <label htmlFor="full-name" className="mb-1 block text-xs font-medium text-slate-700">
                    Admin Full Name *
                  </label>
                  <Input
                    id="full-name"
                    required
                    autoComplete="name"
                    placeholder="Priya Nair"
                    value={fullName}
                    onChange={(e) => setFullName(e.target.value)}
                  />
                </div>
              </>
            )}

            <div>
              <label htmlFor="org-slug" className="mb-1 block text-xs font-medium text-slate-700">
                Workspace Slug {mode === 'register' ? '*' : '(optional)'}
              </label>
              <Input
                id="org-slug"
                required={mode === 'register'}
                placeholder="acme-demo"
                value={organizationSlug}
                onChange={(e) => setOrganizationSlug(e.target.value)}
              />
            </div>

            <div>
              <label htmlFor="login-email" className="mb-1 block text-xs font-medium text-slate-700">
                Email Address *
              </label>
              <Input
                id="login-email"
                type="email"
                required
                autoComplete="email"
                placeholder="hr.admin@acme-demo.peoplepilot.ai"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
              />
            </div>

            <div>
              <label htmlFor="login-password" className="mb-1 block text-xs font-medium text-slate-700">
                Password *
              </label>
              <Input
                id="login-password"
                type="password"
                required
                autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                placeholder="••••••••"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
            </div>

            <Button type="submit" className="w-full" size="lg" disabled={submitting}>
              {submitting
                ? 'Authenticating...'
                : mode === 'login'
                  ? 'Sign In'
                  : 'Create Organization'}
            </Button>
          </form>

          {mode === 'login' && (
            <div className="mt-5 space-y-3 border-t border-slate-100 pt-4">
              <div className="flex items-center justify-between gap-2">
                <span className="flex items-center gap-1.5 text-[11px] font-medium text-slate-600">
                  <ShieldCheck className="h-3.5 w-3.5 text-violet-600" />
                  Explore Nexora Technologies (Demo Org)
                </span>
                <span className="font-mono text-[10px] text-slate-400">nexora-demo</span>
              </div>

              <Button
                type="button"
                variant="secondary"
                className="w-full justify-between"
                disabled={submitting}
                onClick={() => performLogin('priya.mehta@nexora.example', 'DemoPass123!', 'nexora-demo')}
              >
                <span className="inline-flex items-center gap-2">
                  <Sparkles className="h-4 w-4 text-violet-600" />
                  Launch Demo Workspace (HR Admin)
                </span>
                <ArrowRight className="h-4 w-4" />
              </Button>

              <div className="flex flex-wrap gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => fillDemoUser('priya.mehta@nexora.example')}
                >
                  Fill HR Admin
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => fillDemoUser('kabir.malhotra@nexora.example')}
                >
                  Fill IT Admin
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => fillDemoUser('rohan.verma@nexora.example')}
                >
                  Fill Employee
                </Button>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
