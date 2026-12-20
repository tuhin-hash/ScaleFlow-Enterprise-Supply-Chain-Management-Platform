import React from 'react';
import { useNavigate } from 'react-router-dom';
import { Cpu, LogOut, RotateCcw, Shield, Sliders, UserCheck } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { ROLE_DESCRIPTIONS } from '../auth/rbac';
import { QualityTier, usePerformance } from '../context/PerformanceContext';
import { useToast } from '../context/ToastContext';
import { PageTransition } from '../components/PageTransition';
import { PageHeader } from '../components/StateViews';

export const ProfilePage: React.FC = () => {
  const { user, logout } = useAuth();
  const {
    qualityTier,
    effectiveQuality,
    setQualityTier,
    reducedMotion,
    setReducedMotion,
    webglSupported,
    resetPreferences,
  } = usePerformance();
  const toast = useToast();
  const navigate = useNavigate();

  const handleLogout = async () => {
    await logout();
    toast.info('Session revoked', 'JWT JTI blacklisted in Redis and refresh token invalidated.');
    navigate('/login');
  };

  return (
    <PageTransition>
      <PageHeader
        eyebrow="Identity & Rendering Engine"
        title="Profile & Settings"
        subtitle="Inspect your authenticated ScaleFlow identity and tune 3D WebGL performance for your hardware."
      />

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        {/* Identity Card */}
        <div className="glass-panel flex flex-col justify-between p-6">
          <div>
            <div className="mb-4 flex items-center gap-3">
              <div className="flex h-12 w-12 items-center justify-center rounded-xl border border-sf-orange/40 bg-sf-orange/15 text-sf-orange">
                <UserCheck className="h-6 w-6" />
              </div>
              <div>
                <h2 className="font-display text-lg font-bold text-white">{user?.fullName}</h2>
                <p className="font-mono text-xs text-slate-400">{user?.email}</p>
              </div>
            </div>

            <div className="space-y-3 rounded-xl border border-slate-400/15 bg-sf-graphite/70 p-4 text-xs">
              <div className="flex items-center justify-between">
                <span className="text-slate-400">User UUID</span>
                <span className="font-mono text-slate-200">{user?.id}</span>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-slate-400">Assigned Role</span>
                <span className="rounded border border-sf-cyan/30 bg-sf-cyan/10 px-2 py-0.5 font-mono font-semibold text-sf-cyan">
                  {user?.role}
                </span>
              </div>
              <div className="border-t border-slate-400/10 pt-2.5 text-slate-300">
                <p className="mb-1 flex items-center gap-1.5 font-semibold text-white">
                  <Shield className="h-3.5 w-3.5 text-sf-orange" /> Role Capabilities
                </p>
                {user?.role ? ROLE_DESCRIPTIONS[user.role] : '—'}
              </div>
            </div>
          </div>

          <button onClick={handleLogout} className="btn-danger mt-6 w-full text-xs">
            <LogOut className="h-3.5 w-3.5" /> Sign Out & Revoke Access Token
          </button>
        </div>

        {/* 3D Engine & Accessibility Settings */}
        <div className="glass-panel flex flex-col justify-between p-6">
          <div>
            <div className="mb-4 flex items-center gap-3">
              <div className="flex h-12 w-12 items-center justify-center rounded-xl border border-sf-cyan/40 bg-sf-cyan/15 text-sf-cyan">
                <Cpu className="h-6 w-6" />
              </div>
              <div>
                <h2 className="font-display text-lg font-bold text-white">
                  3D Engine & Accessibility
                </h2>
                <p className="text-xs text-slate-400">
                  WebGL status:{' '}
                  <strong className={webglSupported ? 'text-emerald-300' : 'text-amber-300'}>
                    {webglSupported ? `Active (${effectiveQuality})` : 'Unavailable (2D Fallback)'}
                  </strong>
                </p>
              </div>
            </div>

            <div className="space-y-4">
              <div>
                <label className="label-text flex items-center gap-1.5">
                  <Sliders className="h-3.5 w-3.5" /> 3D Render Quality Tier
                </label>
                <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                  {(['auto', 'high', 'balanced', 'low'] as QualityTier[]).map((tier) => (
                    <button
                      key={tier}
                      type="button"
                      onClick={() => setQualityTier(tier)}
                      className={`rounded-lg border px-3 py-2 font-mono text-xs uppercase transition ${
                        qualityTier === tier
                          ? 'border-sf-orange bg-sf-orange/20 text-white'
                          : 'border-slate-400/15 bg-sf-graphite/70 text-slate-400 hover:text-white'
                      }`}
                    >
                      {tier}
                    </button>
                  ))}
                </div>
                <p className="mt-1.5 text-[11px] text-slate-500">
                  Adjusts device pixel ratio (DPR) and particle density. Offscreen scenes pause
                  automatically.
                </p>
              </div>

              <label className="flex cursor-pointer items-center justify-between rounded-xl border border-slate-400/15 bg-sf-graphite/70 p-4 text-xs">
                <div>
                  <p className="font-semibold text-white">Reduced Motion Mode</p>
                  <p className="text-slate-400">
                    Disables continuous 3D auto-rotation and GSAP scroll/entrance motion.
                  </p>
                </div>
                <input
                  type="checkbox"
                  checked={reducedMotion}
                  onChange={(e) => setReducedMotion(e.target.checked)}
                  className="h-4 w-4 accent-sf-orange"
                />
              </label>
            </div>
          </div>

          <button
            type="button"
            onClick={() => {
              resetPreferences();
              toast.success('Preferences reset to system defaults');
            }}
            className="btn-secondary mt-6 w-full text-xs"
          >
            <RotateCcw className="h-3.5 w-3.5" /> Reset Preferences
          </button>
        </div>
      </div>
    </PageTransition>
  );
};
