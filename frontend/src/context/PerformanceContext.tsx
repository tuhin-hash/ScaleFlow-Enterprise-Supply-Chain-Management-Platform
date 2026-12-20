import React, { createContext, useContext, useEffect, useMemo, useState } from 'react';

export type QualityTier = 'auto' | 'high' | 'balanced' | 'low';

interface PerformanceContextValue {
  qualityTier: QualityTier;
  effectiveQuality: 'high' | 'balanced' | 'low';
  setQualityTier: (tier: QualityTier) => void;
  reducedMotion: boolean;
  setReducedMotion: (val: boolean) => void;
  webglSupported: boolean;
  dpr: [number, number] | number;
  particleCount: number;
  animationsEnabled: boolean;
  resetPreferences: () => void;
}

const QUALITY_KEY = 'sf_3d_quality';
const MOTION_KEY = 'sf_reduced_motion';

function detectWebGL(): boolean {
  if (typeof window === 'undefined') return false;
  try {
    const canvas = document.createElement('canvas');
    return Boolean(
      window.WebGLRenderingContext &&
        (canvas.getContext('webgl2') || canvas.getContext('webgl'))
    );
  } catch {
    return false;
  }
}

function detectSystemReducedMotion(): boolean {
  if (typeof window === 'undefined' || !window.matchMedia) return false;
  return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

function autoDetectTier(): 'high' | 'balanced' | 'low' {
  if (typeof navigator === 'undefined') return 'balanced';
  const cores = navigator.hardwareConcurrency ?? 4;
  const mem = (navigator as Navigator & { deviceMemory?: number }).deviceMemory ?? 8;
  if (cores <= 2 || mem <= 4) return 'low';
  if (cores >= 8 && mem >= 8) return 'high';
  return 'balanced';
}

const PerformanceContext = createContext<PerformanceContextValue | null>(null);

export const PerformanceProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [qualityTier, setQualityTierState] = useState<QualityTier>(() => {
    const saved = localStorage.getItem(QUALITY_KEY);
    if (saved === 'auto' || saved === 'high' || saved === 'balanced' || saved === 'low') {
      return saved;
    }
    return 'auto';
  });

  const [reducedMotion, setReducedMotionState] = useState<boolean>(() => {
    const saved = localStorage.getItem(MOTION_KEY);
    if (saved === 'true') return true;
    if (saved === 'false') return false;
    return detectSystemReducedMotion();
  });

  const [webglSupported] = useState<boolean>(() => detectWebGL());

  useEffect(() => {
    if (!window.matchMedia) return;
    const mq = window.matchMedia('(prefers-reduced-motion: reduce)');
    const onChange = (e: MediaQueryListEvent) => {
      if (localStorage.getItem(MOTION_KEY) === null) {
        setReducedMotionState(e.matches);
      }
    };
    mq.addEventListener('change', onChange);
    return () => mq.removeEventListener('change', onChange);
  }, []);

  const setQualityTier = (tier: QualityTier) => {
    setQualityTierState(tier);
    localStorage.setItem(QUALITY_KEY, tier);
  };

  const setReducedMotion = (val: boolean) => {
    setReducedMotionState(val);
    localStorage.setItem(MOTION_KEY, String(val));
  };

  const resetPreferences = () => {
    localStorage.removeItem(QUALITY_KEY);
    localStorage.removeItem(MOTION_KEY);
    setQualityTierState('auto');
    setReducedMotionState(detectSystemReducedMotion());
  };

  const value = useMemo<PerformanceContextValue>(() => {
    const effectiveQuality = qualityTier === 'auto' ? autoDetectTier() : qualityTier;
    const dpr: [number, number] | number =
      effectiveQuality === 'high' ? [1, 1.5] : effectiveQuality === 'balanced' ? [1, 1.25] : 1;
    const particleCount =
      effectiveQuality === 'high' ? 180 : effectiveQuality === 'balanced' ? 95 : 40;
    return {
      qualityTier,
      effectiveQuality,
      setQualityTier,
      reducedMotion,
      setReducedMotion,
      webglSupported,
      dpr,
      particleCount,
      animationsEnabled: !reducedMotion,
      resetPreferences,
    };
  }, [qualityTier, reducedMotion, webglSupported]);

  return <PerformanceContext.Provider value={value}>{children}</PerformanceContext.Provider>;
};

export function usePerformance(): PerformanceContextValue {
  const ctx = useContext(PerformanceContext);
  if (!ctx) throw new Error('usePerformance must be used inside PerformanceProvider');
  return ctx;
}
