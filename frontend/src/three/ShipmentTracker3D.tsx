import React, { useMemo, useRef } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { Html, OrbitControls } from '@react-three/drei';
import * as THREE from 'three';
import type { ShipmentStatus } from '../api/types';
import { usePerformance } from '../context/PerformanceContext';
import { WebGLGuard } from './WebGLGuard';

const MILESTONES: ShipmentStatus[] = [
  'CREATED',
  'READY_FOR_PICKUP',
  'PICKED_UP',
  'IN_TRANSIT',
  'OUT_FOR_DELIVERY',
  'DELIVERED',
];

function getProgress(status: ShipmentStatus): { index: number; color: string; isAlert: boolean } {
  const idx = MILESTONES.indexOf(status);
  if (idx >= 0) {
    return {
      index: idx,
      color: status === 'DELIVERED' ? '#10B981' : '#00D4FF',
      isAlert: false,
    };
  }
  return { index: 3, color: '#EF4444', isAlert: true };
}

const FreightPod: React.FC<{ targetX: number; accent: string; animate: boolean }> = ({
  targetX,
  accent,
  animate,
}) => {
  const truckRef = useRef<THREE.Group>(null);
  const wheelRefs = useRef<(THREE.Mesh | null)[]>([]);

  useFrame(({ clock }, delta) => {
    const dt = Math.min(delta, 0.05);
    if (truckRef.current) {
      truckRef.current.position.x = THREE.MathUtils.lerp(truckRef.current.position.x, targetX, dt * 3);
      if (animate) {
        truckRef.current.position.y = 0.34 + Math.sin(clock.getElapsedTime() * 4) * 0.015;
      }
    }
    if (animate) {
      wheelRefs.current.forEach((w) => {
        if (w) w.rotation.z -= dt * 3.5;
      });
    }
  });

  return (
    <group ref={truckRef} position={[targetX, 0.34, 0]}>
      {/* Chassis */}
      <mesh position={[0, 0.14, 0]}>
        <boxGeometry args={[2.35, 0.16, 0.92]} />
        <meshStandardMaterial color="#111827" metalness={0.85} roughness={0.3} />
      </mesh>
      {/* Cargo container */}
      <mesh position={[-0.36, 0.62, 0]}>
        <boxGeometry args={[1.55, 0.82, 0.96]} />
        <meshStandardMaterial color="#1E293B" metalness={0.72} roughness={0.28} />
      </mesh>
      {/* Emissive container strip */}
      <mesh position={[-0.36, 0.62, 0.49]}>
        <boxGeometry args={[1.3, 0.08, 0.02]} />
        <meshStandardMaterial color={accent} emissive={accent} emissiveIntensity={1.8} toneMapped={false} />
      </mesh>
      <mesh position={[-0.36, 0.62, -0.49]}>
        <boxGeometry args={[1.3, 0.08, 0.02]} />
        <meshStandardMaterial color={accent} emissive={accent} emissiveIntensity={1.8} toneMapped={false} />
      </mesh>
      {/* Autonomous aero cab */}
      <mesh position={[0.78, 0.48, 0]}>
        <boxGeometry args={[0.72, 0.56, 0.9]} />
        <meshStandardMaterial color="#0F172A" metalness={0.9} roughness={0.18} />
      </mesh>
      {/* Windshield visor */}
      <mesh position={[1.15, 0.54, 0]}>
        <boxGeometry args={[0.04, 0.24, 0.78]} />
        <meshStandardMaterial color="#00D4FF" emissive="#00D4FF" emissiveIntensity={1.4} />
      </mesh>
      {/* Headlights */}
      <mesh position={[1.15, 0.28, 0.3]}>
        <boxGeometry args={[0.04, 0.08, 0.14]} />
        <meshStandardMaterial color="#FF6B1A" emissive="#FF6B1A" emissiveIntensity={2.2} toneMapped={false} />
      </mesh>
      <mesh position={[1.15, 0.28, -0.3]}>
        <boxGeometry args={[0.04, 0.08, 0.14]} />
        <meshStandardMaterial color="#FF6B1A" emissive="#FF6B1A" emissiveIntensity={2.2} toneMapped={false} />
      </mesh>
      {/* Wheels */}
      {[-0.82, -0.2, 0.78].map((wx, i) =>
        [-0.48, 0.48].map((wz, j) => (
          <mesh
            key={`${i}-${j}`}
            ref={(el) => {
              wheelRefs.current[i * 2 + j] = el;
            }}
            position={[wx, 0.05, wz]}
            rotation={[Math.PI / 2, 0, 0]}
          >
            <cylinderGeometry args={[0.2, 0.2, 0.14, 16]} />
            <meshStandardMaterial color="#090D14" roughness={0.85} metalness={0.2} />
          </mesh>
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
  const { dpr, animationsEnabled } = usePerformance();
  const { index, color, isAlert } = useMemo(() => getProgress(status), [status]);
  const xs = useMemo(() => MILESTONES.map((_, i) => -5 + i * 2), []);
  const targetX = xs[index] ?? 0;

  return (
    <div className={`relative w-full overflow-hidden rounded-xl border border-slate-400/15 bg-sf-obsidian ${heightClass}`}>
      <WebGLGuard
        title="3D Shipment Journey Corridor"
        subtitle={`Tracking ${trackingNumber} — ${status.replace(/_/g, ' ')}`}
        fallbackMode="shipment"
      >
        {(active) => (
          <Canvas
            dpr={dpr}
            frameloop={active ? 'always' : 'demand'}
            camera={{ position: [0.5, 3.2, 8.6], fov: 38 }}
            gl={{ antialias: true }}
            className="cursor-grab active:cursor-grabbing"
          >
            <color attach="background" args={['#07090E']} />
            <ambientLight intensity={0.5} color="#cbd5e1" />
            <directionalLight position={[5, 10, 6]} intensity={1.6} color="#ffffff" />
            <pointLight position={[targetX, 2.5, 2]} intensity={1.8} color={color} distance={10} />

            {/* Highway deck */}
            <mesh position={[0, 0.05, 0]}>
              <boxGeometry args={[12.8, 0.16, 2.2]} />
              <meshStandardMaterial color="#121824" metalness={0.65} roughness={0.5} />
            </mesh>
            {/* Completed corridor progress bar */}
            <mesh position={[(-5 + targetX) / 2, 0.145, 0]}>
              <boxGeometry args={[Math.max(0.2, targetX + 5), 0.03, 0.18]} />
              <meshStandardMaterial color={color} emissive={color} emissiveIntensity={1.6} toneMapped={false} />
            </mesh>

            {/* Waypoint pylons */}
            {MILESTONES.map((step, i) => {
              const reached = i <= index;
              const nodeColor = isAlert && i === index ? '#EF4444' : reached ? color : '#334155';
              return (
                <group key={step} position={[xs[i], 0, 0]}>
                  <mesh position={[0, 0.18, -1.2]}>
                    <cylinderGeometry args={[0.12, 0.18, 0.36, 12]} />
                    <meshStandardMaterial color="#1E293B" metalness={0.8} roughness={0.3} />
                  </mesh>
                  <mesh position={[0, 0.52, -1.2]}>
                    <sphereGeometry args={[0.14, 14, 14]} />
                    <meshStandardMaterial
                      color={nodeColor}
                      emissive={nodeColor}
                      emissiveIntensity={reached ? 1.8 : 0.2}
                      toneMapped={false}
                    />
                  </mesh>
                  <Html position={[0, i % 2 === 0 ? 0.92 : 1.48, -1.2]} center style={{ pointerEvents: 'none' }}>
                    <span
                      className={`whitespace-nowrap rounded px-1.5 py-0.5 font-mono text-[9px] uppercase ${
                        reached
                          ? 'bg-slate-900/90 text-white border border-slate-400/25'
                          : 'text-slate-500'
                      }`}
                    >
                      {step.replace(/_/g, ' ')}
                    </span>
                  </Html>
                </group>
              );
            })}

            <FreightPod targetX={targetX} accent={isAlert ? '#EF4444' : '#FF6B1A'} animate={animationsEnabled} />
            <OrbitControls enablePan={false} enableZoom minDistance={5} maxDistance={14} maxPolarAngle={Math.PI * 0.48} />
          </Canvas>
        )}
      </WebGLGuard>
    </div>
  );
};
