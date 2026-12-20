import React, { useEffect, useRef } from 'react';
import gsap from 'gsap';
import { usePerformance } from '../context/PerformanceContext';

export const PageTransition: React.FC<{ children: React.ReactNode; className?: string }> = ({
  children,
  className,
}) => {
  const ref = useRef<HTMLDivElement>(null);
  const { animationsEnabled } = usePerformance();

  useEffect(() => {
    const el = ref.current;
    if (!el || !animationsEnabled) return;
    const ctx = gsap.context(() => {
      gsap.fromTo(
        el,
        { opacity: 0, y: 14 },
        { opacity: 1, y: 0, duration: 0.42, ease: 'power2.out', clearProps: 'transform' }
      );
    }, ref);
    return () => ctx.revert();
  }, [animationsEnabled]);

  return (
    <div ref={ref} className={className}>
      {children}
    </div>
  );
};
