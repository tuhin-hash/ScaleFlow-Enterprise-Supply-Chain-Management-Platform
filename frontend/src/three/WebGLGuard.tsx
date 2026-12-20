import React, { Component, useEffect, useRef, useState } from 'react';
import { usePerformance } from '../context/PerformanceContext';
import { Fallback2D } from './Fallback2D';

interface ErrorBoundaryState {
  hasError: boolean;
}

class SceneErrorBoundary extends Component<
  { fallback: React.ReactNode; children: React.ReactNode },
  ErrorBoundaryState
> {
  state: ErrorBoundaryState = { hasError: false };

  static getDerivedStateFromError(): ErrorBoundaryState {
    return { hasError: true };
  }

  componentDidCatch() {
    // Gracefully degrade to 2D fallback without crashing UI
  }

  render() {
    if (this.state.hasError) return this.props.fallback;
    return this.props.children;
  }
}

export function useSceneActive(ref: React.RefObject<HTMLDivElement | null>): boolean {
  const [inView, setInView] = useState(true);
  const [tabVisible, setTabVisible] = useState(
    typeof document === 'undefined' ? true : document.visibilityState === 'visible'
  );

  useEffect(() => {
    const el = ref.current;
    if (!el || typeof IntersectionObserver === 'undefined') return;
    const io = new IntersectionObserver(
      (entries) => {
        setInView(entries.some((e) => e.isIntersecting));
      },
      { threshold: 0.05 }
    );
    io.observe(el);
    return () => io.disconnect();
  }, [ref]);

  useEffect(() => {
    const onVis = () => setTabVisible(document.visibilityState === 'visible');
    document.addEventListener('visibilitychange', onVis);
    return () => document.removeEventListener('visibilitychange', onVis);
  }, []);

  return inView && tabVisible;
}

export const WebGLGuard: React.FC<{
  title: string;
  subtitle?: string;
  fallbackMode?: 'core' | 'globe' | 'warehouse' | 'shipment' | 'pod';
  className?: string;
  children: (active: boolean) => React.ReactNode;
}> = ({ title, subtitle, fallbackMode = 'core', className, children }) => {
  const { webglSupported } = usePerformance();
  const containerRef = useRef<HTMLDivElement>(null);
  const [contextLost, setContextLost] = useState(false);
  const active = useSceneActive(containerRef);

  const fallback = <Fallback2D title={title} subtitle={subtitle} mode={fallbackMode} />;

  useEffect(() => {
    const el = containerRef.current;
    if (!el) return;
    const onLost = (e: Event) => {
      e.preventDefault();
      setContextLost(true);
    };
    const onRestored = () => setContextLost(false);
    el.addEventListener('webglcontextlost', onLost, true);
    el.addEventListener('webglcontextrestored', onRestored, true);
    return () => {
      el.removeEventListener('webglcontextlost', onLost, true);
      el.removeEventListener('webglcontextrestored', onRestored, true);
    };
  }, []);

  return (
    <div ref={containerRef} className={`relative h-full w-full ${className ?? ''}`}>
      {!webglSupported || contextLost ? (
        fallback
      ) : (
        <SceneErrorBoundary fallback={fallback}>{children(active)}</SceneErrorBoundary>
      )}
    </div>
  );
};
