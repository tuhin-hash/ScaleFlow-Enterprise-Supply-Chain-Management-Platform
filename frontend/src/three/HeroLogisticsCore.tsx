import React, { useMemo, useRef, useState } from 'react';
import { Canvas, useFrame, useThree } from '@react-three/fiber';
import { ContactShadows } from '@react-three/drei';
import type { OrbitControls as OrbitControlsImpl } from 'three-stdlib';
import * as THREE from 'three';
import { usePerformance } from '../context/PerformanceContext';
import { INDUSTRIAL_COLORS, PBR_PRESETS, getCorrugatedBumpTexture } from './designSystem';
import { IndustrialStudio } from './IndustrialStudio';
import { CameraResetBridge, OrbitRig, ResetViewOverlay } from './OrbitRig';
import { WebGLGuard } from './WebGLGuard';

const DEFAULT_CAM: [number, number, number] = [5.2, 3.1, 6.0];
const DEFAULT_TARGET: [number, number, number] = [0, 0.45, 0];

const IsoContainerAssembly: React.FC<{ animate: boolean; interacting: boolean }> = ({
  animate,
  interacting,
}) => {
  const hoistRef = useRef<THREE.Group>(null);
  const bumpTex = useMemo(() => getCorrugatedBumpTexture(), []);

  useFrame(({ clock }) => {
    if (!hoistRef.current || !animate || interacting) return;
    // Subtle precision micro-suspension settle (no spinning)
    hoistRef.current.position.y = 0.03 * Math.sin(clock.getElapsedTime() * 1.1);
  });

  // 20ft ISO container scaled proportions: ~3.6m length x 1.55m height x 1.48m width
  const L = 3.6;
  const H = 1.52;
  const W = 1.46;

  return (
    <group ref={hoistRef} position={[0, 0.15, 0]}>
      {/* Main corrugated ISO container body */}
      <mesh castShadow receiveShadow position={[0, H / 2, 0]}>
        <boxGeometry args={[L, H, W]} />
        <meshStandardMaterial
          color={INDUSTRIAL_COLORS.containerSlate}
          metalness={0.62}
          roughness={0.44}
          bumpMap={bumpTex}
          bumpScale={0.025}
        />
      </mesh>

      {/* Top & bottom structural corner rails */}
      {[-W / 2 + 0.04, W / 2 - 0.04].map((z) =>
        [0.04, H - 0.04].map((y) => (
          <mesh key={`rail-${z}-${y}`} castShadow position={[0, y, z]}>
            <boxGeometry args={[L + 0.04, 0.08, 0.08]} />
            <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
          </mesh>
        ))
      )}

      {/* 8 ISO Corner Castings */}
      {[-L / 2, L / 2].map((x) =>
        [0.05, H - 0.05].map((y) =>
          [-W / 2, W / 2].map((z) => (
            <mesh key={`cast-${x}-${y}-${z}`} castShadow position={[x, y, z]}>
              <boxGeometry args={[0.14, 0.13, 0.14]} />
              <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
            </mesh>
          ))
        )
      )}

      {/* Restrained Industrial Orange Corner Identification Plates */}
      <mesh position={[L / 2 - 0.42, H - 0.34, W / 2 + 0.008]}>
        <boxGeometry args={[0.58, 0.14, 0.015]} />
        <meshStandardMaterial {...PBR_PRESETS.rackOrange} />
      </mesh>
      <mesh position={[-L / 2 + 0.42, H - 0.34, -W / 2 - 0.008]}>
        <boxGeometry args={[0.58, 0.14, 0.015]} />
        <meshStandardMaterial {...PBR_PRESETS.rackOrange} />
      </mesh>

      {/* Rear Double Cargo Doors + Locking Bars */}
      {[-0.36, 0.36].map((zOff, i) => (
        <group key={`door-${i}`} position={[L / 2 + 0.015, H / 2, zOff]}>
          <mesh castShadow>
            <boxGeometry args={[0.03, H - 0.16, W / 2 - 0.1]} />
            <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
          </mesh>
          {/* Twin vertical galvanized cam-locking rods */}
          {[-0.18, 0.18].map((rodZ, j) => (
            <mesh key={j} position={[0.03, 0, rodZ]}>
              <cylinderGeometry args={[0.018, 0.018, H - 0.22, 10]} />
              <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
            </mesh>
          ))}
        </group>
      ))}

      {/* Overhead Spreader Frame & Twist-Lock Struts */}
      <mesh castShadow position={[0, H + 0.22, 0]}>
        <boxGeometry args={[L - 0.1, 0.1, W - 0.06]} />
        <meshStandardMaterial {...PBR_PRESETS.rackOrange} />
      </mesh>
      {[-L / 2 + 0.2, L / 2 - 0.2].map((x) =>
        [-W / 2 + 0.18, W / 2 - 0.18].map((z) => (
          <mesh key={`lock-${x}-${z}`} position={[x, H + 0.1, z]}>
            <cylinderGeometry args={[0.035, 0.035, 0.22, 10]} />
            <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
          </mesh>
        ))
      )}

      {/* Hoist cables up to gantry trolley */}
      {[-0.9, 0.9].map((x) =>
        [-0.45, 0.45].map((z) => (
          <mesh key={`cable-${x}-${z}`} position={[x, H + 0.68, z]}>
            <cylinderGeometry args={[0.014, 0.014, 0.88, 8]} />
            <meshStandardMaterial {...PBR_PRESETS.galvanizedSteel} />
          </mesh>
        ))
      )}
    </group>
  );
};

const GantryCradleAndPlinth: React.FC<{ animate: boolean; interacting: boolean }> = ({
  animate,
  interacting,
}) => {
  const turntableRef = useRef<THREE.Group>(null);

  useFrame((_, delta) => {
    if (!turntableRef.current || !animate || interacting) return;
    // Ultra-slow museum turntable drift only when idle
    turntableRef.current.rotation.y += Math.min(delta, 0.05) * 0.075;
  });

  return (
    <group ref={turntableRef}>
      {/* Heavy chamfered industrial turntable plinth */}
      <mesh receiveShadow position={[0, -0.22, 0]}>
        <cylinderGeometry args={[2.75, 2.95, 0.24, 36]} />
        <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
      </mesh>
      <mesh receiveShadow position={[0, -0.07, 0]}>
        <cylinderGeometry args={[2.55, 2.65, 0.08, 36]} />
        <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
      </mesh>
      {/* Brushed steel bezel trim ring */}
      <mesh rotation={[Math.PI / 2, 0, 0]} position={[0, -0.02, 0]}>
        <torusGeometry args={[2.56, 0.022, 10, 64]} />
        <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
      </mesh>

      {/* Container floor saddle pads */}
      {[-1.35, 1.35].map((x) => (
        <mesh key={x} receiveShadow position={[x, 0.04, 0]}>
          <boxGeometry args={[0.28, 0.14, 1.56]} />
          <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
        </mesh>
      ))}

      {/* Twin Steel Portal Gantry Arches */}
      {[-1.3, 1.3].map((x, idx) => (
        <group key={idx} position={[x, 0, 0]}>
          {/* Left & right vertical H-columns */}
          {[-1.12, 1.12].map((z, j) => (
            <group key={j} position={[0, 1.36, z]}>
              <mesh castShadow>
                <boxGeometry args={[0.16, 2.75, 0.16]} />
                <meshStandardMaterial {...PBR_PRESETS.galvanizedSteel} />
              </mesh>
              {/* Anchor baseplate */}
              <mesh position={[0, -1.33, 0]}>
                <boxGeometry args={[0.3, 0.08, 0.3]} />
                <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
              </mesh>
            </group>
          ))}
          {/* Top cross-bridge girder */}
          <mesh castShadow position={[0, 2.78, 0]}>
            <boxGeometry args={[0.2, 0.2, 2.48]} />
            <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
          </mesh>
        </group>
      ))}

      {/* Longitudinal crane bridge rails & overhead trolley */}
      {[-0.65, 0.65].map((z) => (
        <mesh key={z} castShadow position={[0, 2.62, z]}>
          <boxGeometry args={[3.1, 0.12, 0.12]} />
          <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
        </mesh>
      ))}
      <mesh castShadow position={[0, 2.58, 0]}>
        <boxGeometry args={[2.1, 0.16, 1.46]} />
        <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
      </mesh>

      {/* Restrained industrial orange status beacons on gantry corners */}
      {[-1.3, 1.3].map((x) =>
        [-1.15, 1.15].map((z) => (
          <mesh key={`beacon-${x}-${z}`} position={[x, 2.92, z]}>
            <cylinderGeometry args={[0.04, 0.045, 0.08, 12]} />
            <meshStandardMaterial
              color={INDUSTRIAL_COLORS.industrialOrange}
              emissive={INDUSTRIAL_COLORS.industrialOrange}
              emissiveIntensity={1.4}
            />
          </mesh>
        ))
      )}

      <IsoContainerAssembly animate={animate} interacting={interacting} />
    </group>
  );
};

const ScrollRigBridge: React.FC<{ scrollProgress: number; interacting: boolean }> = ({
  scrollProgress,
  interacting,
}) => {
  const { camera } = useThree();
  const desired = useMemo(() => new THREE.Vector3(), []);

  useFrame(() => {
    if (interacting || scrollProgress <= 0.001) return;
    desired.set(
      DEFAULT_CAM[0] - scrollProgress * 0.9,
      DEFAULT_CAM[1] + scrollProgress * 0.75,
      DEFAULT_CAM[2] - scrollProgress * 0.85
    );
    camera.position.lerp(desired, 0.04);
  });

  return null;
};

export const HeroLogisticsCore: React.FC<{ scrollProgress?: number }> = ({
  scrollProgress = 0,
}) => {
  const { dpr, animationsEnabled, effectiveQuality } = usePerformance();
  const controlsRef = useRef<OrbitControlsImpl | null>(null);
  const [interacting, setInteracting] = useState(false);
  const [resetSignal, setResetSignal] = useState(0);

  return (
    <div
      className="relative h-full w-full"
      onDoubleClick={() => setResetSignal((s) => s + 1)}
    >
      <WebGLGuard
        title="ScaleFlow 3D Logistics Centerpiece"
        subtitle="ISO intermodal container & gantry twin (drag to rotate 360°)."
        fallbackMode="core"
      >
        {(active) => (
          <Canvas
            shadows={effectiveQuality !== 'low'}
            dpr={dpr}
            frameloop={active ? 'always' : 'demand'}
            camera={{ position: DEFAULT_CAM, fov: 36 }}
            gl={{ antialias: true, alpha: true, powerPreference: 'high-performance' }}
            className="cursor-grab active:cursor-grabbing"
          >
            <IndustrialStudio keyPosition={[7, 11, 7]} keyIntensity={2.0} envIntensity={0.75} />

            <GantryCradleAndPlinth animate={animationsEnabled} interacting={interacting} />

            {effectiveQuality !== 'low' && (
              <ContactShadows
                position={[0, -0.34, 0]}
                opacity={0.55}
                scale={10}
                blur={2.1}
                far={4}
              />
            )}

            <ScrollRigBridge scrollProgress={scrollProgress} interacting={interacting} />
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
              minPolarAngle={0.22}
              maxPolarAngle={Math.PI * 0.47}
              onUserInteractChange={setInteracting}
            />
          </Canvas>
        )}
      </WebGLGuard>
      <ResetViewOverlay
        onReset={() => setResetSignal((s) => s + 1)}
        hint="Drag 360° to inspect · Double-click to reset"
      />
    </div>
  );
};
