import React, { useMemo, useRef, useState } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { Html } from '@react-three/drei';
import type { OrbitControls as OrbitControlsImpl } from 'three-stdlib';
import * as THREE from 'three';
import type { ShipmentStatus } from '../api/types';
import { usePerformance } from '../context/PerformanceContext';
import { INDUSTRIAL_COLORS, PBR_PRESETS, getCorrugatedBumpTexture } from './designSystem';
import { IndustrialStudio } from './IndustrialStudio';
import { CameraResetBridge, OrbitRig, ResetViewOverlay } from './OrbitRig';
import { WebGLGuard } from './WebGLGuard';

const MILESTONES: ShipmentStatus[] = [
  'CREATED',
  'READY_FOR_PICKUP',
  'PICKED_UP',
  'IN_TRANSIT',
  'OUT_FOR_DELIVERY',
  'DELIVERED',
];

const DEFAULT_CAM: [number, number, number] = [0.6, 3.2, 8.8];
const DEFAULT_TARGET: [number, number, number] = [0, 0.7, 0];

function getProgress(status: ShipmentStatus): { index: number; color: string; isAlert: boolean } {
  const idx = MILESTONES.indexOf(status);
  if (idx >= 0) {
    return {
      index: idx,
      color: status === 'DELIVERED' ? INDUSTRIAL_COLORS.healthyEmerald : INDUSTRIAL_COLORS.industrialOrange,
      isAlert: false,
    };
  }
  return { index: 3, color: INDUSTRIAL_COLORS.criticalRed, isAlert: true };
}

const SemiFreightRig: React.FC<{ targetX: number; accent: string; animate: boolean }> = ({
  targetX,
  accent,
  animate,
}) => {
  const rigRef = useRef<THREE.Group>(null);
  const wheelRefs = useRef<(THREE.Mesh | null)[]>([]);
  const bumpTex = useMemo(() => getCorrugatedBumpTexture(), []);

  useFrame((_, delta) => {
    const dt = Math.min(delta, 0.05);
    if (rigRef.current) {
      const prevX = rigRef.current.position.x;
      rigRef.current.position.x = THREE.MathUtils.lerp(prevX, targetX, dt * 3.0);
      const speed = Math.abs(rigRef.current.position.x - prevX);
      if (animate && speed > 0.001) {
        wheelRefs.current.forEach((w) => {
          if (w) w.rotation.z -= speed * 3.5;
        });
      }
    }
  });

  const axleXs = [-1.18, -0.78, 0.42, 0.82, 1.48];

  return (
    <group ref={rigRef} position={[targetX, 0.16, 0]}>
      {/* Main steel trailer chassis + fifth wheel */}
      <mesh castShadow position={[-0.18, 0.24, 0]}>
        <boxGeometry args={[2.5, 0.12, 0.76]} />
        <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
      </mesh>
      <mesh castShadow position={[0.92, 0.22, 0]}>
        <boxGeometry args={[1.35, 0.14, 0.78]} />
        <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
      </mesh>

      {/* 40ft Corrugated Freight Container */}
      <mesh castShadow receiveShadow position={[-0.35, 0.82, 0]}>
        <boxGeometry args={[2.22, 1.02, 0.94]} />
        <meshStandardMaterial
          color={INDUSTRIAL_COLORS.containerSlate}
          metalness={0.62}
          roughness={0.42}
          bumpMap={bumpTex}
          bumpScale={0.02}
        />
      </mesh>
      {/* Container top/bottom frame rails + status fleet stripe */}
      <mesh position={[-0.35, 0.82, 0.48]}>
        <boxGeometry args={[2.0, 0.07, 0.015]} />
        <meshStandardMaterial color={accent} emissive={accent} emissiveIntensity={0.8} />
      </mesh>
      <mesh position={[-0.35, 0.82, -0.48]}>
        <boxGeometry args={[2.0, 0.07, 0.015]} />
        <meshStandardMaterial color={accent} emissive={accent} emissiveIntensity={0.8} />
      </mesh>

      {/* Aero Tractor Cab */}
      <mesh castShadow position={[1.1, 0.66, 0]}>
        <boxGeometry args={[0.66, 0.74, 0.88]} />
        <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
      </mesh>
      {/* Sloped Engine Hood */}
      <mesh castShadow position={[1.54, 0.5, 0]}>
        <boxGeometry args={[0.38, 0.44, 0.82]} />
        <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
      </mesh>
      {/* Chrome Radiator Grille */}
      <mesh position={[1.74, 0.48, 0]}>
        <boxGeometry args={[0.03, 0.34, 0.52]} />
        <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
      </mesh>
      {/* Tinted Windshield */}
      <mesh position={[1.43, 0.8, 0]}>
        <boxGeometry args={[0.04, 0.26, 0.76]} />
        <meshStandardMaterial color="#1E293B" metalness={0.9} roughness={0.12} />
      </mesh>
      {/* Twin Vertical Exhaust Stacks */}
      {[-0.4, 0.4].map((z) => (
        <mesh key={z} position={[0.8, 0.98, z]}>
          <cylinderGeometry args={[0.025, 0.025, 0.62, 10]} />
          <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
        </mesh>
      ))}
      {/* Warm Headlights */}
      {[-0.3, 0.3].map((z) => (
        <mesh key={`hl-${z}`} position={[1.74, 0.34, z]}>
          <boxGeometry args={[0.03, 0.07, 0.12]} />
          <meshStandardMaterial color="#FDE68A" emissive="#FDE68A" emissiveIntensity={1.6} />
        </mesh>
      ))}

      {/* 5 Axles (10 Rubber Tires + Brushed Steel Hubs) */}
      {axleXs.map((wx, i) =>
        [-0.44, 0.44].map((wz, j) => (
          <group key={`w-${i}-${j}`} position={[wx, 0.14, wz]}>
            <mesh
              ref={(el) => {
                wheelRefs.current[i * 2 + j] = el;
              }}
              rotation={[Math.PI / 2, 0, 0]}
              castShadow
            >
              <cylinderGeometry args={[0.19, 0.19, 0.12, 18]} />
              <meshStandardMaterial {...PBR_PRESETS.rubberTire} />
            </mesh>
            <mesh rotation={[Math.PI / 2, 0, 0]}>
              <cylinderGeometry args={[0.09, 0.09, 0.13, 12]} />
              <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
            </mesh>
          </group>
        ))
      )}
    </group>
  );
};

export const ShipmentTracker3D: React.FC<{
  status: ShipmentStatus;
  trackingNumber: string;
  heightClass?: string;
}> = ({ status, trackingNumber, heightClass = 'h-[280px]' }) => {
  const { dpr, animationsEnabled, effectiveQuality } = usePerformance();
  const controlsRef = useRef<OrbitControlsImpl | null>(null);
  const [resetSignal, setResetSignal] = useState(0);

  const { index, color, isAlert } = useMemo(() => getProgress(status), [status]);
  const xs = useMemo(() => MILESTONES.map((_, i) => -5 + i * 2), []);
  const targetX = xs[index] ?? 0;

  return (
    <div
      className={`relative w-full overflow-hidden rounded-xl border border-slate-400/15 bg-sf-obsidian ${heightClass}`}
      onDoubleClick={() => setResetSignal((s) => s + 1)}
    >
      <WebGLGuard
        title="3D Shipment Logistics Corridor"
        subtitle={`Tracking ${trackingNumber} — ${status.replace(/_/g, ' ')}`}
        fallbackMode="shipment"
      >
        {(active) => (
          <Canvas
            shadows={effectiveQuality !== 'low'}
            dpr={dpr}
            frameloop={active ? 'always' : 'demand'}
            camera={{ position: DEFAULT_CAM, fov: 38 }}
            gl={{ antialias: true }}
            className="cursor-grab active:cursor-grabbing"
          >
            <color attach="background" args={[INDUSTRIAL_COLORS.obsidianBg]} />
            <IndustrialStudio keyPosition={[6, 10, 7]} keyIntensity={1.7} envIntensity={0.65} />

            {/* Asphalt Highway Deck */}
            <mesh receiveShadow position={[0, 0.04, 0]}>
              <boxGeometry args={[14.2, 0.14, 2.5]} />
              <meshStandardMaterial color={INDUSTRIAL_COLORS.asphaltRoad} roughness={0.92} metalness={0.05} />
            </mesh>
            {/* Concrete Shoulders & Steel Guardrails */}
            {[-1.22, 1.22].map((z) => (
              <group key={z}>
                <mesh position={[0, 0.14, z]}>
                  <boxGeometry args={[14.2, 0.06, 0.16]} />
                  <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
                </mesh>
                <mesh position={[0, 0.34, z]}>
                  <boxGeometry args={[14.2, 0.07, 0.04]} />
                  <meshStandardMaterial {...PBR_PRESETS.galvanizedSteel} />
                </mesh>
              </group>
            ))}

            {/* Painted Highway Dashes */}
            {[-5.5, -4, -2.5, -1, 0.5, 2, 3.5, 5].map((x) => (
              <mesh key={x} position={[x, 0.115, 0]}>
                <boxGeometry args={[0.75, 0.008, 0.06]} />
                <meshStandardMaterial color="#64748B" roughness={0.8} />
              </mesh>
            ))}

            {/* Completed Route Progress Strip */}
            <mesh position={[(-5 + targetX) / 2, 0.116, -0.82]}>
              <boxGeometry args={[Math.max(0.25, targetX + 5), 0.012, 0.08]} />
              <meshStandardMaterial color={color} emissive={color} emissiveIntensity={1.0} />
            </mesh>

            {/* Steel Milestone Bollards & Staggered Non-Overlapping Labels */}
            {MILESTONES.map((step, i) => {
              const reached = i <= index;
              const nodeColor = isAlert && i === index ? INDUSTRIAL_COLORS.criticalRed : reached ? color : '#334155';
              return (
                <group key={step} position={[xs[i], 0, -1.25]}>
                  <mesh castShadow position={[0, 0.28, 0]}>
                    <cylinderGeometry args={[0.07, 0.1, 0.48, 12]} />
                    <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
                  </mesh>
                  <mesh position={[0, 0.56, 0]}>
                    <cylinderGeometry args={[0.08, 0.08, 0.08, 12]} />
                    <meshStandardMaterial
                      color={nodeColor}
                      emissive={nodeColor}
                      emissiveIntensity={reached ? 1.4 : 0.15}
                    />
                  </mesh>
                  <Html position={[0, i % 2 === 0 ? 0.92 : 1.48, 0]} center style={{ pointerEvents: 'none' }}>
                    <span
                      className={`whitespace-nowrap rounded px-1.5 py-0.5 font-mono text-[9px] uppercase ${
                        reached
                          ? 'border border-slate-400/25 bg-slate-900/90 text-white'
                          : 'text-slate-500'
                      }`}
                    >
                      {step.replace(/_/g, ' ')}
                    </span>
                  </Html>
                </group>
              );
            })}

            <SemiFreightRig
              targetX={targetX}
              accent={isAlert ? INDUSTRIAL_COLORS.criticalRed : INDUSTRIAL_COLORS.industrialOrange}
              animate={animationsEnabled}
            />

            <CameraResetBridge
              controlsRef={controlsRef}
              defaultPosition={DEFAULT_CAM}
              defaultTarget={DEFAULT_TARGET}
              resetSignal={resetSignal}
            />
            <OrbitRig
              controlsRef={controlsRef}
              defaultPosition={DEFAULT_CAM}
              defaultTarget={DEFAULT_TARGET}
              enablePan={false}
              enableZoom
              minDistance={5}
              maxDistance={15}
              maxPolarAngle={Math.PI * 0.47}
            />
          </Canvas>
        )}
      </WebGLGuard>
      <ResetViewOverlay
        onReset={() => setResetSignal((s) => s + 1)}
        hint="Drag 360° · Scroll zoom · Double-click to reset"
      />
    </div>
  );
};
