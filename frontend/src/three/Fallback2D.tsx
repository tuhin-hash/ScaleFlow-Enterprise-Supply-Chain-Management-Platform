import React from 'react';
import { Boxes, Globe2, Package, Shield, Truck } from 'lucide-react';

export const Fallback2D: React.FC<{
  title: string;
  subtitle?: string;
  mode?: 'core' | 'globe' | 'warehouse' | 'shipment' | 'pod';
}> = ({ title, subtitle, mode = 'core' }) => {
  const Icon =
    mode === 'globe'
      ? Globe2
      : mode === 'warehouse'
        ? Boxes
        : mode === 'shipment'
          ? Truck
          : mode === 'pod'
            ? Package
            : Shield;

  return (
    <div className="relative flex h-full min-h-[220px] w-full flex-col items-center justify-center overflow-hidden rounded-xl border border-slate-400/15 bg-gradient-to-br from-sf-graphite via-sf-charcoal to-sf-obsidian p-6 text-center">
      <div
        className="pointer-events-none absolute inset-0 opacity-20"
        style={{
          backgroundImage:
            'radial-gradient(circle at 50% 45%, rgba(255,107,26,0.35), transparent 55%), linear-gradient(to right, rgba(0,212,255,0.12) 1px, transparent 1px), linear-gradient(to bottom, rgba(0,212,255,0.12) 1px, transparent 1px)',
          backgroundSize: '100% 100%, 32px 32px, 32px 32px',
        }}
      />
      <div className="relative z-10 flex h-16 w-16 items-center justify-center rounded-2xl border border-sf-orange/40 bg-sf-orange/15 text-sf-orange shadow-orange-glow">
        <Icon className="h-8 w-8" />
      </div>
      <h4 className="relative z-10 mt-4 font-display text-sm font-semibold text-white">{title}</h4>
      <p className="relative z-10 mt-1 max-w-xs text-xs text-slate-400">
        {subtitle ?? 'Interactive 2D fallback active (WebGL unavailable or paused).'}
      </p>
    </div>
  );
};
