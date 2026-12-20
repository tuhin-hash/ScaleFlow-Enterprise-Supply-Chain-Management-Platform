import React, { useEffect, useRef } from 'react';
import gsap from 'gsap';
import { usePerformance } from '../context/PerformanceContext';

interface AnimatedCounterProps {
  value: number;
  decimals?: number;
  prefix?: string;
  suffix?: string;
  duration?: number;
  className?: string;
}

export const AnimatedCounter: React.FC<AnimatedCounterProps> = ({
  value,
  decimals = 0,
  prefix = '',
  suffix = '',
  duration = 0.9,
  className,
}) => {
  const spanRef = useRef<HTMLSpanElement>(null);
  const prevRef = useRef(0);
  const { animationsEnabled } = usePerformance();

  useEffect(() => {
    const el = spanRef.current;
    if (!el) return;
    const format = (n: number) =>
      `${prefix}${n.toLocaleString('en-US', {
        minimumFractionDigits: decimals,
        maximumFractionDigits: decimals,
      })}${suffix}`;

    if (!animationsEnabled) {
      el.textContent = format(value);
      prevRef.current = value;
      return;
    }

    const proxy = { val: prevRef.current };
    const tween = gsap.to(proxy, {
      val: value,
      duration,
      ease: 'power2.out',
      onUpdate: () => {
        el.textContent = format(proxy.val);
      },
      onComplete: () => {
        prevRef.current = value;
      },
    });
    return () => {
      tween.kill();
    };
  }, [value, decimals, prefix, suffix, duration, animationsEnabled]);

  return (
    <span ref={spanRef} className={`tabular-nums ${className ?? ''}`}>
      {prefix}
      {value.toLocaleString('en-US', {
        minimumFractionDigits: decimals,
        maximumFractionDigits: decimals,
      })}
      {suffix}
    </span>
  );
};
