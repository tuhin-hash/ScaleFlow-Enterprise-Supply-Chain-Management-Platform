import React, { useRef, useState } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { ContactShadows } from '@react-three/drei';
import type { OrbitControls as OrbitControlsImpl } from 'three-stdlib';
import * as THREE from 'three';
import { usePerformance } from '../context/PerformanceContext';
import { INDUSTRIAL_COLORS, PBR_PRESETS } from './designSystem';
import { IndustrialStudio } from './IndustrialStudio';
import { CameraResetBridge, OrbitRig, ResetViewOverlay } from './OrbitRig';
import { WebGLGuard } from './WebGLGuard';

const DEFAULT_CAM: [number, number, number] = [3.4, 2.2, 4.0];
const DEFAULT_TARGET: [number, number, number] = [0, 0.2, 0];

const SecurityMonolith: React.FC<{ animate: boolean; interacting: boolean }> = ({
  animate,
  interacting,
}) => {
  const rotorRef = useRef<THREE.Group>(null);

  useFrame((_, delta) => {
    if (!rotorRef.current || !animate || interacting) return;
    rotorRef.current.rotation.y += Math.min(delta, 0.05) * 0.18;
  });

  return (
    <group>
      {/* Heavy anodized plinth */}
      <mesh receiveShadow position={[0, -1.05, 0]}>
        <cylinderGeometry args={[1.45, 1.6, 0.2, 24]} />
        <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
      </mesh>
      <mesh receiveShadow position={[0, -0.92, 0]}>
        <cylinderGeometry args={[1.25, 1.32, 0.08, 24]} />
        <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
      </mesh>

      {/* Outer machined vault frame */}
      <group ref={rotorRef} position={[0, 0.22, 0]}>
        {/* Twin vertical steel armor plates */}
        {[-0.68, 0.68].map((x, i) => (
          <mesh key={i} castShadow position={[x, 0, 0]}>
            <boxGeometry args={[0.24, 1.95, 1.15]} />
            <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
          </mesh>
        ))}
        {/* Top & bottom locking caps */}
        {[-0.86, 0.86].map((y, i) => (
          <mesh key={i} castShadow position={[0, y, 0]}>
            <boxGeometry args={[1.65, 0.22, 1.24]} />
            <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
          </mesh>
        ))}
        {/* Central recessed cryptographic core cylinder */}
        <mesh castShadow>
          <cylinderGeometry args={[0.42, 0.42, 1.48, 20]} />
          <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
        </mesh>
        {/* Machined locking collars */}
        {[-0.36, 0, 0.36].map((y) => (
          <mesh key={y} position={[0, y, 0]} rotation={[Math.PI / 2, 0, 0]}>
            <torusGeometry args={[0.45, 0.032, 10, 32]} />
            <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
          </mesh>
        ))}
        {/* Restrained industrial orange keyway slit */}
        <mesh position={[0, 0, 0.46]}>
          <boxGeometry args={[0.06, 0.9, 0.04]} />
          <meshStandardMaterial
            color={INDUSTRIAL_COLORS.industrialOrange}
            emissive={INDUSTRIAL_COLORS.industrialOrange}
            emissiveIntensity={1.3}
          />
        </mesh>
      </group>
    </group>
  );
};

export const AuthCube3D: React.FC = () => {
  const { dpr, animationsEnabled, effectiveQuality } = usePerformance();
  const controlsRef = useRef<OrbitControlsImpl | null>(null);
  const [interacting, setInteracting] = useState(false);
  const [resetSignal, setResetSignal] = useState(0);

  return (
    <div
      className="relative h-full w-full"
      onDoubleClick={() => setResetSignal((s) => s + 1)}
    >
      <WebGLGuard title="ScaleFlow Auth Vault" fallbackMode="core">
        {(active) => (
          <Canvas
            shadows={effectiveQuality !== 'low'}
            dpr={dpr}
            frameloop={active ? 'always' : 'demand'}
            camera={{ position: DEFAULT_CAM, fov: 36 }}
            gl={{ antialias: true, alpha: true }}
            className="cursor-grab active:cursor-grabbing"
          >
            <IndustrialStudio keyPosition={[5, 8, 6]} keyIntensity={1.8} envIntensity={0.7} />
            <SecurityMonolith animate={animationsEnabled} interacting={interacting} />
            {effectiveQuality !== 'low' && (
              <ContactShadows position={[0, -1.16, 0]} opacity={0.5} scale={6} blur={2} far={3} />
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
              enableZoom={false}
              minPolarAngle={0.25}
              maxPolarAngle={Math.PI * 0.49}
              onUserInteractChange={setInteracting}
            />
          </Canvas>
        )}
      </WebGLGuard>
      <ResetViewOverlay
        onReset={() => setResetSignal((s) => s + 1)}
        hint="Drag 360° · Double-click to reset"
      />
    </div>
  );
};
