import React, { Suspense, lazy, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import gsap from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import {
  ArrowRight,
  Box,
  Boxes,
  Cpu,
  Globe2,
  Lock,
  Radio,
  ShieldCheck,
  Truck,
  Zap,
} from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { usePerformance } from '../context/PerformanceContext';
import { REFERENCE_PREVIEW_NODES } from '../three/geo';
import { LoadingState } from '../components/StateViews';

gsap.registerPlugin(ScrollTrigger);

const HeroLogisticsCore = lazy(() =>
  import('../three/HeroLogisticsCore').then((m) => ({ default: m.HeroLogisticsCore }))
);
const GlobalSupplyGlobe = lazy(() =>
  import('../three/GlobalSupplyGlobe').then((m) => ({ default: m.GlobalSupplyGlobe }))
);

const CAPABILITIES = [
  {
    icon: Boxes,
    title: '3D Warehouse Digital Twin',
    desc: 'Inspect live rack capacity, reserved stock, and low-stock thresholds mapped directly from PostgreSQL 14.',
    accent: 'text-sf-orange',
  },
  {
    icon: Zap,
    title: 'Saga Order Orchestration',
    desc: 'Idempotent orders with optimistic stock locking, simulated payments, and automated compensation.',
    accent: 'text-sf-cyan',
  },
  {
    icon: Radio,
    title: 'Kafka + Outbox Streaming',
    desc: 'At-least-once transactional outbox publishing across 6 domain topics with DLT recovery and dedupe.',
    accent: 'text-blue-400',
  },
  {
    icon: ShieldCheck,
    title: 'Zero-Trust Gateway Security',
    desc: 'Fail-closed Redis JWT revocation, atomic Lua rate limits, refresh-token reuse containment, and RBAC.',
    accent: 'text-emerald-400',
  },
  {
    icon: Truck,
    title: 'Live Shipment Corridor',
    desc: 'Track customer and inbound supplier freight with 3D milestone visualization and idempotent receiving.',
    accent: 'text-amber-400',
  },
  {
    icon: Cpu,
    title: 'Adaptive WebGL Engine',
    desc: 'Visibility-paused rendering, adaptive DPR, reduced-motion support, and graceful 2D fallback.',
    accent: 'text-purple-400',
  },
];

export const LandingPage: React.FC = () => {
  const { isAuthenticated } = useAuth();
  const { animationsEnabled } = usePerformance();
  const pageRef = useRef<HTMLDivElement>(null);
  const heroTriggerRef = useRef<HTMLDivElement>(null);
  const [scrollProgress, setScrollProgress] = useState(0);

  useEffect(() => {
    const el = pageRef.current;
    if (!el || !animationsEnabled) return;

    const ctx = gsap.context(() => {
      gsap.from('.hero-stagger', {
        y: 28,
        opacity: 0,
        duration: 0.75,
        stagger: 0.1,
        ease: 'power3.out',
      });

      if (heroTriggerRef.current) {
        ScrollTrigger.create({
          trigger: heroTriggerRef.current,
          start: 'top top',
          end: 'bottom top',
          scrub: 0.4,
          onUpdate: (self) => setScrollProgress(self.progress),
        });
      }

      gsap.utils.toArray<HTMLElement>('.reveal-card').forEach((card) => {
        gsap.from(card, {
          y: 26,
          opacity: 0,
          duration: 0.65,
          ease: 'power2.out',
          scrollTrigger: {
            trigger: card,
            start: 'top 86%',
            once: true,
          },
        });
      });
    }, pageRef);

    return () => ctx.revert();
  }, [animationsEnabled]);

  return (
    <div ref={pageRef} className="min-h-screen bg-sf-obsidian text-slate-100">
      {/* Top Navbar */}
      <header className="fixed inset-x-0 top-0 z-40 border-b border-slate-400/10 bg-sf-obsidian/70 backdrop-blur-xl">
        <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6 lg:px-8">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg border border-sf-orange/45 bg-sf-orange/15 text-sf-orange shadow-orange-glow">
              <Box className="h-5 w-5" />
            </div>
            <span className="font-display text-lg font-bold tracking-tight text-white">
              SCALE<span className="text-sf-orange">FLOW</span>
            </span>
          </div>

          <nav className="hidden items-center gap-7 text-sm text-slate-300 md:flex">
            <a href="#platform" className="transition hover:text-white">Platform</a>
            <a href="#network" className="transition hover:text-white">Global Twin</a>
            <a href="#architecture" className="transition hover:text-white">Architecture</a>
          </nav>

          <div className="flex items-center gap-2.5">
            {isAuthenticated ? (
              <Link to="/dashboard" className="btn-primary py-2 text-xs sm:text-sm">
                Open Command Centre <ArrowRight className="h-4 w-4" />
              </Link>
            ) : (
              <>
                <Link to="/login" className="btn-ghost text-xs sm:text-sm">Sign In</Link>
                <Link to="/register" className="btn-primary py-2 text-xs sm:text-sm">
                  Launch <ArrowRight className="h-4 w-4" />
                </Link>
              </>
            )}
          </div>
        </div>
      </header>

      {/* Hero Section with Full 360° Interactive 3D Logistics Core */}
      <section
        ref={heroTriggerRef}
        className="relative flex min-h-screen items-center overflow-hidden pt-16"
      >
        {/* Background Industrial Grid & Radial Lighting */}
        <div
          className="pointer-events-none absolute inset-0 industrial-bg-grid bg-industrial-grid opacity-70"
          aria-hidden="true"
        />
        <div
          className="pointer-events-none absolute left-1/4 top-1/4 h-[520px] w-[520px] rounded-full bg-sf-orange/10 blur-[120px]"
          aria-hidden="true"
        />
        <div
          className="pointer-events-none absolute bottom-10 right-1/4 h-[420px] w-[420px] rounded-full bg-sf-cyan/10 blur-[110px]"
          aria-hidden="true"
        />

        <div className="relative z-10 mx-auto grid w-full max-w-7xl grid-cols-1 items-center gap-10 px-4 py-12 sm:px-6 lg:grid-cols-12 lg:px-8">
          <div className="lg:col-span-5">
            <div className="hero-stagger mb-5 inline-flex items-center gap-2 rounded-full border border-sf-orange/35 bg-sf-orange/10 px-3 py-1 font-mono text-[11px] uppercase tracking-[0.18em] text-orange-200">
              <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-sf-orange" />
              Enterprise Digital Twin · Stages 1–9
            </div>

            <h1 className="hero-stagger font-display text-4xl font-bold leading-[1.06] tracking-tight text-white sm:text-5xl lg:text-6xl">
              Command Your{' '}
              <span className="bg-gradient-to-r from-sf-orange via-amber-400 to-sf-cyan bg-clip-text text-transparent">
                Supply Chain
              </span>{' '}
              in Real 3D.
            </h1>

            <p className="hero-stagger mt-5 max-w-xl text-base leading-relaxed text-slate-300">
              ScaleFlow fuses 8 hardened Spring Boot microservices, PostgreSQL 14, Apache Kafka
              transactional outbox streaming, and Memurai Redis into an interactive WebGL command
              centre and warehouse digital twin.
            </p>

            <div className="hero-stagger mt-8 flex flex-wrap items-center gap-3.5">
              <Link
                to={isAuthenticated ? '/dashboard' : '/register'}
                className="btn-primary px-6 py-3 text-sm"
              >
                {isAuthenticated ? 'Enter Command Centre' : 'Create Operator Account'}
                <ArrowRight className="h-4 w-4" />
              </Link>
              <Link to="/login" className="btn-secondary px-6 py-3 text-sm">
                <Lock className="h-4 w-4 text-sf-cyan" />
                Sign In to Live Gateway
              </Link>
            </div>

            <div className="hero-stagger mt-9 grid grid-cols-3 gap-4 border-t border-slate-400/15 pt-6">
              <div>
                <p className="font-display text-2xl font-bold text-white">8</p>
                <p className="font-mono text-[10px] uppercase tracking-wider text-slate-400">
                  Microservices
                </p>
              </div>
              <div>
                <p className="font-display text-2xl font-bold text-sf-cyan">103</p>
                <p className="font-mono text-[10px] uppercase tracking-wider text-slate-400">
                  Verified Tests
                </p>
              </div>
              <div>
                <p className="font-display text-2xl font-bold text-sf-orange">360°</p>
                <p className="font-mono text-[10px] uppercase tracking-wider text-slate-400">
                  Interactive 3D
                </p>
              </div>
            </div>
          </div>

          {/* Real Interactive 3D Hero Rig */}
          <div className="relative h-[420px] sm:h-[520px] lg:col-span-7 lg:h-[600px]">
            <Suspense fallback={<LoadingState label="Initializing 3D Logistics Core…" className="h-full" />}>
              <HeroLogisticsCore scrollProgress={scrollProgress} />
            </Suspense>
            <div className="pointer-events-none absolute bottom-3 left-1/2 -translate-x-1/2 rounded-full border border-slate-400/20 bg-sf-obsidian/80 px-3.5 py-1 font-mono text-[10px] uppercase tracking-widest text-slate-300 backdrop-blur-md">
              Drag 360° to inspect · Scroll for camera rail
            </div>
          </div>
        </div>
      </section>

      {/* Capabilities Matrix */}
      <section id="platform" className="relative border-t border-slate-400/10 py-24">
        <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
          <div className="mb-14 max-w-2xl">
            <p className="mb-2 font-mono text-[11px] uppercase tracking-[0.2em] text-sf-cyan">
              Engineered for Reliability
            </p>
            <h2 className="font-display text-3xl font-bold text-white sm:text-4xl">
              Not another static template. A live operational digital twin.
            </h2>
          </div>

          <div className="grid grid-cols-1 gap-5 md:grid-cols-2 lg:grid-cols-3">
            {CAPABILITIES.map((cap) => {
              const Icon = cap.icon;
              return (
                <div key={cap.title} className="reveal-card glass-panel-hover p-6">
                  <div className="mb-4 inline-flex rounded-xl border border-slate-400/15 bg-slate-900/80 p-3">
                    <Icon className={`h-5 w-5 ${cap.accent}`} />
                  </div>
                  <h3 className="font-display text-lg font-semibold text-white">{cap.title}</h3>
                  <p className="mt-2 text-sm leading-relaxed text-slate-400">{cap.desc}</p>
                </div>
              );
            })}
          </div>
        </div>
      </section>

      {/* Interactive 3D Global Supply Chain Preview */}
      <section id="network" className="border-t border-slate-400/10 bg-sf-graphite/50 py-24">
        <div className="mx-auto grid max-w-7xl grid-cols-1 items-center gap-12 px-4 sm:px-6 lg:grid-cols-12 lg:px-8">
          <div className="lg:col-span-5">
            <p className="mb-2 inline-flex items-center gap-2 font-mono text-[11px] uppercase tracking-[0.2em] text-sf-orange">
              <Globe2 className="h-3.5 w-3.5" /> Interactive Network Preview
            </p>
            <h2 className="font-display text-3xl font-bold text-white sm:text-4xl">
              Global Supply Corridors in Motion
            </h2>
            <p className="mt-4 text-sm leading-relaxed text-slate-300">
              Drag to orbit 360° and zoom across supplier origins and regional fulfillment hubs.
              Once authenticated, this exact globe connects directly to live warehouse and supplier
              records from the ScaleFlow backend.
            </p>
            <div className="mt-5 rounded-lg border border-amber-500/25 bg-amber-500/10 px-3.5 py-2.5 text-xs text-amber-200">
              Preview notice: Unauthenticated landing view displays <strong>sample reference nodes</strong>.
              Authenticated pages show strictly live database records.
            </div>
            <Link to={isAuthenticated ? '/suppliers' : '/login'} className="btn-primary mt-6">
              Connect to Live Network <ArrowRight className="h-4 w-4" />
            </Link>
          </div>
          <div className="glass-panel p-2 lg:col-span-7">
            <Suspense fallback={<LoadingState label="Loading 3D Supply Globe…" className="h-[420px]" />}>
              <GlobalSupplyGlobe nodes={REFERENCE_PREVIEW_NODES} heightClass="h-[420px]" />
            </Suspense>
          </div>
        </div>
      </section>

      {/* Architecture Strip */}
      <section id="architecture" className="border-t border-slate-400/10 py-20">
        <div className="mx-auto max-w-7xl px-4 text-center sm:px-6 lg:px-8">
          <p className="font-mono text-[11px] uppercase tracking-[0.2em] text-slate-400">
            Powered by ScaleFlow Stage 8 Hardened Stack
          </p>
          <div className="mt-6 flex flex-wrap items-center justify-center gap-3">
            {[
              'Java 21',
              'Spring Boot 3.4',
              'Spring Cloud Gateway',
              'PostgreSQL 14',
              'Apache Kafka 4.1',
              'Memurai / Redis 7.2',
              'React 18 + TS',
              'Three.js / R3F',
              'GSAP ScrollTrigger',
            ].map((tech) => (
              <span
                key={tech}
                className="rounded-full border border-slate-400/15 bg-sf-charcoal/80 px-4 py-1.5 font-mono text-xs text-slate-300"
              >
                {tech}
              </span>
            ))}
          </div>
          <p className="mt-10 text-xs text-slate-500">
            ScaleFlow — Enterprise Supply Chain Management Platform · Native Docker-Free Architecture
          </p>
        </div>
      </section>
    </div>
  );
};
