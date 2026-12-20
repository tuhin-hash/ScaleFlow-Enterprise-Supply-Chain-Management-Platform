import React from 'react';
import { AlertTriangle, ChevronLeft, ChevronRight, Inbox, Loader2, ShieldAlert } from 'lucide-react';
import { cn } from '../utils/format';

export const PageHeader: React.FC<{
  title: string;
  subtitle?: string;
  eyebrow?: string;
  actions?: React.ReactNode;
}> = ({ title, subtitle, eyebrow, actions }) => (
  <div className="mb-6 flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
    <div>
      {eyebrow && (
        <p className="mb-1 flex items-center gap-2 font-mono text-[11px] uppercase tracking-[0.2em] text-sf-orange">
          <span className="h-1.5 w-1.5 rounded-full bg-sf-orange shadow-orange-glow" />
          {eyebrow}
        </p>
      )}
      <h1 className="text-2xl font-bold tracking-tight text-white sm:text-3xl">{title}</h1>
      {subtitle && <p className="mt-1 max-w-2xl text-sm text-slate-400">{subtitle}</p>}
    </div>
    {actions && <div className="flex flex-wrap items-center gap-2.5">{actions}</div>}
  </div>
);

export const LoadingState: React.FC<{ label?: string; className?: string }> = ({
  label = 'Synchronizing with ScaleFlow services…',
  className,
}) => (
  <div
    className={cn(
      'flex flex-col items-center justify-center gap-3 rounded-xl border border-slate-400/10 bg-sf-charcoal/40 py-14 text-slate-400',
      className
    )}
  >
    <Loader2 className="h-6 w-6 animate-spin text-sf-cyan" />
    <p className="text-xs font-medium tracking-wide">{label}</p>
  </div>
);

export const EmptyState: React.FC<{
  title: string;
  description: string;
  action?: React.ReactNode;
  icon?: React.ReactNode;
}> = ({ title, description, action, icon }) => (
  <div className="flex flex-col items-center justify-center rounded-xl border border-dashed border-slate-400/20 bg-sf-charcoal/30 px-6 py-12 text-center">
    <div className="mb-3 rounded-xl border border-slate-400/15 bg-slate-800/50 p-3 text-slate-400">
      {icon ?? <Inbox className="h-6 w-6" />}
    </div>
    <h3 className="text-sm font-semibold text-slate-200">{title}</h3>
    <p className="mt-1 max-w-md text-xs text-slate-400">{description}</p>
    {action && <div className="mt-4">{action}</div>}
  </div>
);

export const ErrorBanner: React.FC<{
  message: string;
  onRetry?: () => void;
  className?: string;
}> = ({ message, onRetry, className }) => (
  <div
    className={cn(
      'flex flex-wrap items-center justify-between gap-3 rounded-xl border border-red-500/35 bg-red-950/35 px-4 py-3 text-sm text-red-200',
      className
    )}
  >
    <div className="flex items-center gap-2.5">
      <AlertTriangle className="h-4 w-4 shrink-0 text-red-400" />
      <span>{message}</span>
    </div>
    {onRetry && (
      <button onClick={onRetry} className="btn-ghost text-xs text-red-200 hover:bg-red-500/20">
        Retry
      </button>
    )}
  </div>
);

export const AccessNotice: React.FC<{ roleRequired: string; message?: string }> = ({
  roleRequired,
  message,
}) => (
  <div className="glass-panel flex flex-col items-center justify-center gap-3 px-6 py-14 text-center">
    <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 p-3 text-amber-300">
      <ShieldAlert className="h-6 w-6" />
    </div>
    <h3 className="text-base font-semibold text-white">Restricted Module</h3>
    <p className="max-w-md text-sm text-slate-400">
      {message ??
        `Your current role does not have permission to access this module. Required role: ${roleRequired}.`}
    </p>
  </div>
);

export const PaginationBar: React.FC<{
  page: number;
  totalPages: number;
  totalElements: number;
  onPageChange: (nextPage: number) => void;
}> = ({ page, totalPages, totalElements, onPageChange }) => {
  if (totalElements === 0 && totalPages <= 1) return null;
  const safeTotalPages = Math.max(totalPages, 1);
  return (
    <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-slate-400/10 pt-3 text-xs text-slate-400">
      <span className="tabular-nums">
        Page <strong className="text-slate-200">{page + 1}</strong> of{' '}
        <strong className="text-slate-200">{safeTotalPages}</strong> ·{' '}
        <strong className="text-slate-200">{totalElements}</strong> total records
      </span>
      <div className="flex items-center gap-2">
        <button
          disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}
          className="btn-secondary px-2.5 py-1.5 text-xs"
        >
          <ChevronLeft className="h-3.5 w-3.5" /> Prev
        </button>
        <button
          disabled={page + 1 >= safeTotalPages}
          onClick={() => onPageChange(page + 1)}
          className="btn-secondary px-2.5 py-1.5 text-xs"
        >
          Next <ChevronRight className="h-3.5 w-3.5" />
        </button>
      </div>
    </div>
  );
};
