import React from 'react';
import { cn } from '../utils/format';

const COLOR_MAP: Record<string, string> = {
  // Healthy / terminal success
  ACTIVE: 'border-emerald-500/30 bg-emerald-500/15 text-emerald-300',
  AVAILABLE: 'border-emerald-500/30 bg-emerald-500/15 text-emerald-300',
  CONFIRMED: 'border-emerald-500/30 bg-emerald-500/15 text-emerald-300',
  SUCCEEDED: 'border-emerald-500/30 bg-emerald-500/15 text-emerald-300',
  DELIVERED: 'border-emerald-500/30 bg-emerald-500/15 text-emerald-300',
  RECEIVED: 'border-emerald-500/30 bg-emerald-500/15 text-emerald-300',
  COMPLETED: 'border-emerald-500/30 bg-emerald-500/15 text-emerald-300',
  COMMITTED: 'border-emerald-500/30 bg-emerald-500/15 text-emerald-300',
  SENT: 'border-emerald-500/30 bg-emerald-500/15 text-emerald-300',
  HEALTHY: 'border-emerald-500/30 bg-emerald-500/15 text-emerald-300',

  // Active / in-progress cyan/blue
  PROCESSING: 'border-sf-cyan/35 bg-sf-cyan/15 text-cyan-200',
  IN_TRANSIT: 'border-sf-cyan/35 bg-sf-cyan/15 text-cyan-200',
  OUT_FOR_DELIVERY: 'border-sf-cyan/35 bg-sf-cyan/15 text-cyan-200',
  ACKNOWLEDGED: 'border-blue-500/35 bg-blue-500/15 text-blue-200',
  PICKED_UP: 'border-blue-500/35 bg-blue-500/15 text-blue-200',
  SUBMITTED: 'border-blue-500/35 bg-blue-500/15 text-blue-200',
  READY_FOR_PICKUP: 'border-indigo-500/35 bg-indigo-500/15 text-indigo-200',
  RESERVED: 'border-blue-500/35 bg-blue-500/15 text-blue-200',
  READ: 'border-slate-500/30 bg-slate-500/15 text-slate-300',

  // Pending / warning amber/orange
  PENDING: 'border-amber-500/35 bg-amber-500/15 text-amber-200',
  PAYMENT_PENDING: 'border-amber-500/35 bg-amber-500/15 text-amber-200',
  PENDING_INVENTORY: 'border-amber-500/35 bg-amber-500/15 text-amber-200',
  PARTIALLY_RECEIVED: 'border-sf-orange/40 bg-sf-orange/15 text-orange-200',
  PARTIALLY_REFUNDED: 'border-amber-500/35 bg-amber-500/15 text-amber-200',
  INITIATED: 'border-amber-500/35 bg-amber-500/15 text-amber-200',
  DRAFT: 'border-slate-400/25 bg-slate-600/20 text-slate-300',
  CREATED: 'border-slate-400/25 bg-slate-600/20 text-slate-300',
  LOW_STOCK: 'border-sf-orange/45 bg-sf-orange/15 text-orange-200',
  REFUNDED: 'border-purple-500/35 bg-purple-500/15 text-purple-200',
  RELEASED: 'border-slate-500/30 bg-slate-500/15 text-slate-300',

  // Critical / failed / inactive
  FAILED: 'border-red-500/40 bg-red-500/15 text-red-300',
  FAILED_DELIVERY: 'border-red-500/40 bg-red-500/15 text-red-300',
  CANCELLED: 'border-red-500/30 bg-red-500/10 text-red-300',
  SUSPENDED: 'border-red-500/40 bg-red-500/15 text-red-300',
  OUT_OF_STOCK: 'border-red-500/40 bg-red-500/15 text-red-300',
  CRITICAL: 'border-red-500/40 bg-red-500/15 text-red-300',
  RETURNED: 'border-orange-500/35 bg-orange-500/15 text-orange-300',
  INACTIVE: 'border-slate-500/30 bg-slate-700/30 text-slate-400',
  DISCONTINUED: 'border-slate-500/30 bg-slate-700/30 text-slate-400',
};

export const StatusBadge: React.FC<{
  status: string;
  label?: string;
  className?: string;
}> = ({ status, label, className }) => {
  const key = status.toUpperCase();
  const style = COLOR_MAP[key] || 'border-slate-500/30 bg-slate-700/30 text-slate-300';
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-[11px] font-semibold uppercase tracking-wide',
        style,
        className
      )}
    >
      <span className="h-1.5 w-1.5 rounded-full bg-current opacity-80" />
      {label ?? status.replace(/_/g, ' ')}
    </span>
  );
};
