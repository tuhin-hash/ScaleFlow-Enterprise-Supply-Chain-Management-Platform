import React, { Suspense, lazy, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ArrowLeft, ArrowRight, Box, Loader2, ShieldCheck } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../context/ToastContext';
import { extractApiError } from '../api/http';
import { ROLE_DESCRIPTIONS } from '../auth/rbac';
import type { Role } from '../api/types';
import { LoadingState } from '../components/StateViews';

const AuthCube3D = lazy(() =>
  import('../three/AuthCube3D').then((m) => ({ default: m.AuthCube3D }))
);

const ALL_ROLES: Role[] = [
  'ADMIN',
  'WAREHOUSE_MANAGER',
  'PROCUREMENT_MANAGER',
  'PROCUREMENT_OFFICER',
  'SUPPLIER',
  'SUPPORT',
  'CUSTOMER',
];

export const AuthPage: React.FC<{ mode: 'login' | 'register' }> = ({ mode }) => {
  const { login, register } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from || '/dashboard';

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [fullName, setFullName] = useState('');
  const [role, setRole] = useState<Role>('ADMIN');
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    if (mode === 'register' && password.length < 8) {
      setErrorMsg('Password must be at least 8 characters long.');
      return;
    }
    setSubmitting(true);
    try {
      if (mode === 'login') {
        const user = await login({ email: email.trim(), password });
        toast.success(`Welcome back, ${user.fullName}`, `Authenticated as ${user.role}`);
      } else {
        const user = await register({
          email: email.trim(),
          password,
          fullName: fullName.trim(),
          role,
        });
        toast.success('Account created', `Signed in as ${user.role}`);
      }
      navigate(from, { replace: true });
    } catch (err) {
      const apiErr = extractApiError(err);
      setErrorMsg(apiErr.message);
      if (apiErr.status === 429) {
        toast.warning('Gateway Rate Limit Reached', apiErr.message);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="grid min-h-screen grid-cols-1 bg-sf-obsidian lg:grid-cols-12">
      {/* Left 3D Brand Terminal */}
      <div className="relative hidden flex-col justify-between overflow-hidden border-r border-slate-400/15 bg-sf-graphite p-10 lg:col-span-6 lg:flex">
        <div className="industrial-bg-grid pointer-events-none absolute inset-0 bg-industrial-grid opacity-55" />
        <Link to="/" className="relative z-10 inline-flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-lg border border-sf-orange/40 bg-sf-orange/15 text-sf-orange shadow-orange-glow">
            <Box className="h-5 w-5" />
          </div>
          <span className="font-display text-lg font-bold tracking-tight text-white">
            SCALE<span className="text-sf-orange">FLOW</span>
          </span>
        </Link>

        <div className="relative z-10 my-auto h-[380px] w-full">
          <Suspense fallback={<LoadingState label="Booting Security Core…" className="h-full" />}>
            <AuthCube3D />
          </Suspense>
        </div>

        <div className="relative z-10 rounded-xl border border-slate-400/15 bg-sf-charcoal/80 p-5 backdrop-blur-md">
          <div className="flex items-center gap-2 text-sm font-semibold text-white">
            <ShieldCheck className="h-4 w-4 text-sf-cyan" /> Hardened JWT + Redis Session Gate
          </div>
          <p className="mt-1.5 text-xs leading-relaxed text-slate-400">
            Tokens are routed through ScaleFlow API Gateway (<code className="text-slate-300">:8080</code>)
            with `iss`/`aud`/`typ` verification, rotating refresh tokens with reuse containment,
            atomic Lua rate limits, and fail-closed Redis JTI revocation.
          </p>
        </div>
      </div>

      {/* Right Auth Form */}
      <div className="flex flex-col justify-center px-6 py-12 sm:px-12 lg:col-span-6">
        <div className="mx-auto w-full max-w-md">
          <Link
            to="/"
            className="mb-8 inline-flex items-center gap-1.5 text-xs font-medium text-slate-400 transition hover:text-white"
          >
            <ArrowLeft className="h-3.5 w-3.5" /> Back to 3D Landing
          </Link>

          <p className="font-mono text-[11px] uppercase tracking-[0.2em] text-sf-orange">
            {mode === 'login' ? 'Operator Access' : 'Provision Access'}
          </p>
          <h1 className="mt-1 font-display text-3xl font-bold text-white">
            {mode === 'login' ? 'Sign In to ScaleFlow' : 'Create Account'}
          </h1>
          <p className="mt-1.5 text-sm text-slate-400">
            {mode === 'login'
              ? 'Authenticate against Auth Service via the API Gateway.'
              : 'Register directly with ScaleFlow Auth Service and select your RBAC role.'}
          </p>

          <form onSubmit={handleSubmit} className="mt-7 space-y-4">
            {mode === 'register' && (
              <div>
                <label className="label-text" htmlFor="fullName">Full Name</label>
                <input
                  id="fullName"
                  type="text"
                  required
                  minLength={2}
                  maxLength={150}
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  className="input-field"
                  placeholder="Aarav Sharma"
                />
              </div>
            )}

            <div>
              <label className="label-text" htmlFor="email">Work Email</label>
              <input
                id="email"
                type="email"
                required
                autoComplete="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                className="input-field"
                placeholder="operator@scaleflow.io"
              />
            </div>

            <div>
              <label className="label-text" htmlFor="password">Password</label>
              <input
                id="password"
                type="password"
                required
                minLength={mode === 'register' ? 8 : 1}
                autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                className="input-field"
                placeholder={mode === 'register' ? 'Minimum 8 characters' : '••••••••'}
              />
            </div>

            {mode === 'register' && (
              <div>
                <label className="label-text" htmlFor="role">RBAC Role</label>
                <select
                  id="role"
                  value={role}
                  onChange={(e) => setRole(e.target.value as Role)}
                  className="input-field"
                >
                  {ALL_ROLES.map((r) => (
                    <option key={r} value={r}>
                      {r}
                    </option>
                  ))}
                </select>
                <p className="mt-1.5 text-[11px] text-slate-400">{ROLE_DESCRIPTIONS[role]}</p>
              </div>
            )}

            {errorMsg && (
              <div className="rounded-lg border border-red-500/40 bg-red-950/40 px-3.5 py-2.5 text-xs text-red-200">
                {errorMsg}
              </div>
            )}

            <button type="submit" disabled={submitting} className="btn-primary w-full py-3">
              {submitting ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" /> Authenticating…
                </>
              ) : (
                <>
                  {mode === 'login' ? 'Sign In' : 'Create & Launch'}
                  <ArrowRight className="h-4 w-4" />
                </>
              )}
            </button>
          </form>

          <p className="mt-6 text-center text-xs text-slate-400">
            {mode === 'login' ? (
              <>
                New operator?{' '}
                <Link to="/register" className="font-semibold text-sf-cyan hover:underline">
                  Create an account
                </Link>
              </>
            ) : (
              <>
                Already provisioned?{' '}
                <Link to="/login" className="font-semibold text-sf-cyan hover:underline">
                  Sign in
                </Link>
              </>
            )}
          </p>
        </div>
      </div>
    </div>
  );
};
