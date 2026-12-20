import React, { useRef } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { OrbitControls } from '@react-three/drei';
import * as THREE from 'three';
import { usePerformance } from '../context/PerformanceContext';
import { WebGLGuard } from './WebGLGuard';

const StockPodMesh: React.FC<{
  available: number;
  reserved: number;
  threshold: number;
  animate: boolean;
}> = ({ available, reserved, threshold, animate }) => {
  const groupRef = useRef<THREE.Group>(null);
  const ringRef = useRef<THREE.Mesh>(null);

  const capacity = Math.max(threshold * 2.5, available + reserved, 20);
  const availRatio = Math.min(1, Math.max(0.04, available / capacity));
  const resRatio = Math.min(1 - availRatio, Math.max(0, reserved / capacity));
  const isLow = available <= threshold;
  const accent = available <= 0 ? '#EF4444' : isLow ? '#FF6B1A' : '#10B981';

  useFrame(({ clock }, delta) => {
    const dt = Math.min(delta, 0.05);
    if (animate && groupRef.current) {
      groupRef.current.rotation.y += dt * 0.35;
    }
    if (animate && ringRef.current) {
      const pulse = isLow ? 1 + Math.sin(clock.getElapsedTime() * 5) * 0.08 : 1;
      ringRef.current.scale.setScalar(pulse);
    }
  });

  const availH = availRatio * 1.9;
  const resH = resRatio * 1.9;

  return (
    <group ref={groupRef}>
      {/* Base cap */}
      <mesh position={[0, -1.08, 0]}>
        <cylinderGeometry args={[1.08, 1.2, 0.22, 8]} />
        <meshStandardMaterial color="#111827" metalness={0.86} roughness={0.28} />
      </mesh>
      {/* Top cap */}
      <mesh position={[0, 1.08, 0]}>
        <cylinderGeometry args={[1.2, 1.08, 0.18, 8]} />
        <meshStandardMaterial color="#111827" metalness={0.86} roughness={0.28} />
      </mesh>
      {/* Corner structural rods */}
      {[0, Math.PI / 2, Math.PI, (3 * Math.PI) / 2].map((a, i) => (
        <mesh key={i} position={[Math.cos(a) * 1.02, 0, Math.sin(a) * 1.02]}>
          <cylinderGeometry args={[0.04, 0.04, 2.08, 8]} />
          <meshStandardMaterial color="#475569" metalness={0.9} roughness={0.22} />
        </mesh>
      ))}
      {/* Transparent containment shell */}
      <mesh>
        <cylinderGeometry args={[0.92, 0.92, 2.0, 24]} />
        <meshStandardMaterial color="#94A3B8" transparent opacity={0.1} roughness={0.1} metalness={0.3} />
      </mesh>
      {/* Available stock column */}
      <mesh position={[0, -0.95 + availH / 2, 0]}>
        <cylinderGeometry args={[0.76, 0.76, availH, 24]} />
        <meshStandardMaterial color={accent} emissive={accent} emissiveIntensity={1.1} roughness={0.25} />
      </mesh>
      {/* Reserved stock cap */}
      {resH > 0.02 && (
        <mesh position={[0, -0.95 + availH + resH / 2 + 0.02, 0]}>
          <cylinderGeometry args={[0.72, 0.72, resH, 24]} />
          <meshStandardMaterial color="#00D4FF" emissive="#00D4FF" emissiveIntensity={1.2} roughness={0.25} />
        </mesh>
      )}
      {/* Low-stock alert halo */}
      <mesh ref={ringRef} rotation={[Math.PI / 2, 0, 0]} position={[0, 0, 0]}>
        <torusGeometry args={[1.28, 0.028, 10, 48]} />
        <meshStandardMaterial color={accent} emissive={accent} emissiveIntensity={isLow ? 2.2 : 1.0} toneMapped={false} />
      </mesh>
    </group>
  );
};

export const InventoryShowcase3D: React.FC<{
  available: number;
  reserved: number;
  threshold: number;
  sku: string;
}> = ({ available, reserved, threshold, sku }) => {
  const { dpr, animationsEnabled } = usePerformance();
  return (
    <div className="relative h-[240px] w-full overflow-hidden rounded-xl border border-slate-400/15 bg-sf-obsidian">
      <WebGLGuard title={`3D Stock Pod — ${sku}`} fallbackMode="pod">
        {(active) => (
          <Canvas
            dpr={dpr}
            frameloop={active ? 'always' : 'demand'}
            camera={{ position: [0, 1.3, 4.3], fov: 38 }}
            gl={{ antialias: true, alpha: true }}
            className="cursor-grab active:cursor-grabbing"
          >
            <ambientLight intensity={0.45} />
            <directionalLight position={[4, 6, 5]} intensity={1.5} />
            <pointLight position={[-3, 1, 3]} intensity={1.2} color="#00D4FF" />
            <StockPodMesh
              available={available}
              reserved={reserved}
              threshold={threshold}
              animate={animationsEnabled}
            />
            <OrbitControls enablePan={false} enableZoom={false} />
          </Canvas>
        )}
      </WebGLGuard>
    </div>
  );
};
