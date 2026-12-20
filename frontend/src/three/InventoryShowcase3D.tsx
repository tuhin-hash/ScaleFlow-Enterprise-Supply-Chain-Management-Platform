import React, { useMemo, useRef, useState } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { ContactShadows } from '@react-three/drei';
import type { OrbitControls as OrbitControlsImpl } from 'three-stdlib';
import * as THREE from 'three';
import { usePerformance } from '../context/PerformanceContext';
import { INDUSTRIAL_COLORS, PBR_PRESETS } from './designSystem';
import { IndustrialStudio } from './IndustrialStudio';
import { CameraResetBridge, OrbitRig, ResetViewOverlay } from './OrbitRig';
import { WebGLGuard } from './WebGLGuard';

const DEFAULT_CAM: [number, number, number] = [2.9, 2.1, 3.4];
const DEFAULT_TARGET: [number, number, number] = [0, 0.35, 0];

const PalletizedStockUnit: React.FC<{
  available: number;
  reserved: number;
  threshold: number;
  animate: boolean;
  interacting: boolean;
}> = ({ available, reserved, threshold, animate, interacting }) => {
  const stageRef = useRef<THREE.Group>(null);

  const capacity = Math.max(threshold * 2.5, available + reserved, 20);
  const utilRatio = Math.min(1, Math.max(0.03, (available + reserved) / capacity));
  const isLow = available <= threshold;
  const statusColor =
    available <= 0
      ? INDUSTRIAL_COLORS.criticalRed
      : isLow
        ? INDUSTRIAL_COLORS.industrialOrange
        : INDUSTRIAL_COLORS.healthyEmerald;

  // Map available units to 0..12 physical cartons on a 2x2x3 grid
  const cartonCount = available <= 0 ? 0 : Math.min(12, Math.max(1, Math.round((available / capacity) * 12)));
  const reservedCrates = reserved <= 0 ? 0 : Math.min(4, Math.max(1, Math.round((reserved / capacity) * 6)));

  const cartonPositions = useMemo(() => {
    const pts: Array<[number, number, number]> = [];
    for (let layer = 0; layer < 3; layer++) {
      for (const x of [-0.32, 0.32]) {
        for (const z of [-0.26, 0.26]) {
          pts.push([x, 0.12 + layer * 0.34, z]);
        }
      }
    }
    return pts;
  }, []);

  useFrame((_, delta) => {
    if (!stageRef.current || !animate || interacting) return;
    stageRef.current.rotation.y += Math.min(delta, 0.05) * 0.14;
  });

  return (
    <group ref={stageRef}>
      {/* Brushed steel inspection turntable plinth */}
      <mesh receiveShadow position={[0, -0.34, 0]}>
        <cylinderGeometry args={[1.25, 1.38, 0.18, 32]} />
        <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
      </mesh>
      <mesh receiveShadow position={[0, -0.22, 0]}>
        <cylinderGeometry args={[1.15, 1.2, 0.06, 32]} />
        <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
      </mesh>

      {/* Plinth front utilization gauge bar */}
      <mesh position={[0, -0.34, 1.31]}>
        <boxGeometry args={[1.1, 0.06, 0.04]} />
        <meshStandardMaterial color="#1E293B" />
      </mesh>
      <mesh position={[-(1.04 * (1 - utilRatio)) / 2, -0.34, 1.335]}>
        <boxGeometry args={[1.04 * utilRatio, 0.04, 0.02]} />
        <meshStandardMaterial color={statusColor} emissive={statusColor} emissiveIntensity={1.2} />
      </mesh>

      {/* Wooden EUR Pallet */}
      <mesh castShadow receiveShadow position={[0, -0.14, 0]}>
        <boxGeometry args={[1.4, 0.09, 1.15]} />
        <meshStandardMaterial {...PBR_PRESETS.palletWood} />
      </mesh>

      {/* Galvanized Steel Protective Corner Posts */}
      {[-0.66, 0.66].map((x) =>
        [-0.54, 0.54].map((z) => (
          <mesh key={`post-${x}-${z}`} castShadow position={[x, 0.45, z]}>
            <boxGeometry args={[0.045, 1.18, 0.045]} />
            <meshStandardMaterial {...PBR_PRESETS.galvanizedSteel} />
          </mesh>
        ))
      )}

      {/* Physical Corrugated Cartons (Available Stock) */}
      {cartonPositions.slice(0, cartonCount).map(([x, y, z], idx) => (
        <group key={`c-${idx}`} position={[x, y, z]}>
          <mesh castShadow>
            <boxGeometry args={[0.52, 0.3, 0.42]} />
            <meshStandardMaterial {...PBR_PRESETS.cardboard} />
          </mesh>
          <mesh position={[0, 0.152, 0]}>
            <boxGeometry args={[0.1, 0.005, 0.42]} />
            <meshStandardMaterial color="#D6C5AE" roughness={0.6} />
          </mesh>
        </group>
      ))}

      {/* Blue-Strapped Reserved Crates (Top / Side Staging) */}
      {Array.from({ length: reservedCrates }).map((_, idx) => {
        const x = idx % 2 === 0 ? -0.3 : 0.3;
        const z = idx < 2 ? -0.24 : 0.24;
        return (
          <group key={`r-${idx}`} position={[x, 1.14, z]}>
            <mesh castShadow>
              <boxGeometry args={[0.46, 0.26, 0.38]} />
              <meshStandardMaterial color="#1E3A5F" metalness={0.35} roughness={0.6} />
            </mesh>
            <mesh>
              <boxGeometry args={[0.48, 0.04, 0.4]} />
              <meshStandardMaterial color="#3B82F6" emissive="#3B82F6" emissiveIntensity={0.65} />
            </mesh>
          </group>
        );
      })}

      {/* Restrained Industrial Status Beacon on Corner Post */}
      <mesh position={[0.66, 1.09, 0.54]}>
        <cylinderGeometry args={[0.04, 0.045, 0.09, 12]} />
        <meshStandardMaterial color={statusColor} emissive={statusColor} emissiveIntensity={1.4} />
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
  const { dpr, animationsEnabled, effectiveQuality } = usePerformance();
  const controlsRef = useRef<OrbitControlsImpl | null>(null);
  const [interacting, setInteracting] = useState(false);
  const [resetSignal, setResetSignal] = useState(0);

  return (
    <div
      className="relative h-[250px] w-full overflow-hidden rounded-xl border border-slate-400/15 bg-sf-obsidian"
      onDoubleClick={() => setResetSignal((s) => s + 1)}
    >
      <WebGLGuard title={`3D Stock Pallet — ${sku}`} fallbackMode="pod">
        {(active) => (
          <Canvas
            shadows={effectiveQuality !== 'low'}
            dpr={dpr}
            frameloop={active ? 'always' : 'demand'}
            camera={{ position: DEFAULT_CAM, fov: 36 }}
            gl={{ antialias: true, alpha: true }}
            className="cursor-grab active:cursor-grabbing"
          >
            <IndustrialStudio keyPosition={[4, 7, 5]} keyIntensity={1.7} envIntensity={0.68} />
            <PalletizedStockUnit
              available={available}
              reserved={reserved}
              threshold={threshold}
              animate={animationsEnabled}
              interacting={interacting}
            />
            {effectiveQuality !== 'low' && (
              <ContactShadows position={[0, -0.44, 0]} opacity={0.48} scale={5} blur={1.8} far={3} />
            )}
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
              minDistance={2.2}
              maxDistance={6.0}
              maxPolarAngle={Math.PI * 0.48}
              onUserInteractChange={setInteracting}
            />
          </Canvas>
        )}
      </WebGLGuard>
      <ResetViewOverlay
        onReset={() => setResetSignal((s) => s + 1)}
        hint="Drag 360° · Double-click reset"
      />
    </div>
  );
};
