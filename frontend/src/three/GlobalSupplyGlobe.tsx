import React, { useMemo, useRef, useState } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { Html } from '@react-three/drei';
import type { OrbitControls as OrbitControlsImpl } from 'three-stdlib';
import * as THREE from 'three';
import { usePerformance } from '../context/PerformanceContext';
import { INDUSTRIAL_COLORS, PBR_PRESETS } from './designSystem';
import { buildArcCurve, GlobeNode, latLngToVec3 } from './geo';
import { IndustrialStudio } from './IndustrialStudio';
import { CameraResetBridge, OrbitRig, ResetViewOverlay } from './OrbitRig';
import { WebGLGuard } from './WebGLGuard';
import { getWorldMapTexture } from './worldMapTexture';

const GLOBE_RADIUS = 1.95;
const DEFAULT_CAM: [number, number, number] = [0, 1.3, 5.2];
const DEFAULT_TARGET: [number, number, number] = [0, 0, 0];

const RouteCourier: React.FC<{
  curve: THREE.QuadraticBezierCurve3;
  speed: number;
  offset: number;
  color: string;
  animate: boolean;
}> = ({ curve, speed, offset, color, animate }) => {
  const ref = useRef<THREE.Mesh>(null);
  useFrame(({ clock }) => {
    if (!ref.current) return;
    const t = animate ? (clock.getElapsedTime() * speed + offset) % 1 : 0.5;
    ref.current.position.copy(curve.getPoint(t));
  });
  return (
    <mesh ref={ref}>
      <sphereGeometry args={[0.028, 10, 10]} />
      <meshStandardMaterial color={color} emissive={color} emissiveIntensity={1.4} />
    </mesh>
  );
};

const GlobeContent: React.FC<{
  nodes: GlobeNode[];
  selectedId?: string | null;
  onSelectNode?: (node: GlobeNode) => void;
  animate: boolean;
}> = ({ nodes, selectedId, onSelectNode, animate }) => {
  const [hoveredId, setHoveredId] = useState<string | null>(null);
  const worldMap = useMemo(() => getWorldMapTexture(), []);

  const markerPositions = useMemo(
    () =>
      nodes.map((node) => {
        const surfacePos = latLngToVec3(node.lat, node.lng, GLOBE_RADIUS);
        const normal = surfacePos.clone().normalize();
        const quat = new THREE.Quaternion().setFromUnitVectors(new THREE.Vector3(0, 1, 0), normal);
        return { node, pos: surfacePos, quat };
      }),
    [nodes]
  );

  const arcs = useMemo(() => {
    if (markerPositions.length < 2) return [];
    const warehouses = markerPositions.filter((m) => m.node.kind === 'warehouse');
    const suppliers = markerPositions.filter((m) => m.node.kind === 'supplier');
    const pairs: { start: THREE.Vector3; end: THREE.Vector3; color: string; offset: number }[] = [];

    if (warehouses.length > 0 && suppliers.length > 0) {
      suppliers.slice(0, 12).forEach((s, idx) => {
        const w = warehouses[idx % warehouses.length];
        pairs.push({
          start: s.pos,
          end: w.pos,
          color: idx % 2 === 0 ? INDUSTRIAL_COLORS.rackBeamOrange : INDUSTRIAL_COLORS.steelBlue,
          offset: (idx * 0.23) % 1,
        });
      });
    } else {
      for (let i = 0; i < Math.min(markerPositions.length - 1, 8); i++) {
        pairs.push({
          start: markerPositions[i].pos,
          end: markerPositions[(i + 1) % markerPositions.length].pos,
          color: i % 2 === 0 ? INDUSTRIAL_COLORS.rackBeamOrange : INDUSTRIAL_COLORS.steelBlue,
          offset: (i * 0.31) % 1,
        });
      }
    }

    return pairs.map((p) => {
      const curve = buildArcCurve(p.start, p.end, GLOBE_RADIUS);
      const geometry = new THREE.TubeGeometry(curve, 36, 0.009, 6, false);
      return { curve, geometry, color: p.color, offset: p.offset };
    });
  }, [markerPositions]);

  return (
    <group>
      {/* Cartographic Globe Sphere */}
      <mesh receiveShadow>
        <sphereGeometry args={[GLOBE_RADIUS, 64, 48]} />
        <meshStandardMaterial
          map={worldMap}
          metalness={0.22}
          roughness={0.62}
        />
      </mesh>

      {/* Subtle atmosphere edge rim */}
      <mesh>
        <sphereGeometry args={[GLOBE_RADIUS + 0.08, 48, 32]} />
        <meshBasicMaterial color="#3B82F6" transparent opacity={0.045} side={THREE.BackSide} />
      </mesh>

      {/* Precision Brushed-Steel Equatorial & Meridian Gimbal Rings */}
      <mesh rotation={[Math.PI / 2, 0, 0]}>
        <torusGeometry args={[GLOBE_RADIUS + 0.18, 0.012, 10, 84]} />
        <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
      </mesh>
      <mesh rotation={[0.35, 0.25, 0]}>
        <torusGeometry args={[GLOBE_RADIUS + 0.26, 0.009, 10, 84]} />
        <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
      </mesh>

      {/* Restrained Shipping Corridors */}
      {arcs.map((arc, i) => (
        <group key={i}>
          <mesh geometry={arc.geometry}>
            <meshStandardMaterial
              color={arc.color}
              emissive={arc.color}
              emissiveIntensity={0.45}
              transparent
              opacity={0.72}
            />
          </mesh>
          <RouteCourier
            curve={arc.curve}
            speed={0.18 + (i % 3) * 0.05}
            offset={arc.offset}
            color={arc.color}
            animate={animate}
          />
        </group>
      ))}

      {/* Machined Hex-Pedestal Location Markers */}
      {markerPositions.map(({ node, pos, quat }) => {
        const isSelected = selectedId === node.id;
        const isHovered = hoveredId === node.id;
        const color =
          node.kind === 'warehouse'
            ? INDUSTRIAL_COLORS.industrialOrange
            : node.status === 'INACTIVE' || node.status === 'SUSPENDED'
              ? '#D97706'
              : '#60A5FA';

        return (
          <group key={node.id} position={pos} quaternion={quat}>
            {/* Machined steel base collar */}
            <mesh position={[0, 0.025, 0]}>
              <cylinderGeometry args={[0.048, 0.058, 0.05, 6]} />
              <meshStandardMaterial {...PBR_PRESETS.brushedSteel} />
            </mesh>
            {/* Clickable status beacon cap */}
            <mesh
              position={[0, 0.075, 0]}
              onClick={(e) => {
                e.stopPropagation();
                onSelectNode?.(node);
              }}
              onPointerOver={(e) => {
                e.stopPropagation();
                setHoveredId(node.id);
                document.body.style.cursor = 'pointer';
              }}
              onPointerOut={() => {
                setHoveredId(null);
                document.body.style.cursor = 'auto';
              }}
            >
              <cylinderGeometry
                args={[
                  isSelected ? 0.052 : isHovered ? 0.044 : 0.034,
                  isSelected ? 0.052 : 0.038,
                  isSelected ? 0.07 : 0.05,
                  6,
                ]}
              />
              <meshStandardMaterial
                color={color}
                emissive={color}
                emissiveIntensity={isSelected ? 1.8 : 1.0}
              />
            </mesh>

            {(isHovered || isSelected) && (
              <Html position={[0, 0.16, 0]} distanceFactor={7.5} style={{ pointerEvents: 'none' }}>
                <div className="whitespace-nowrap rounded-lg border border-slate-400/25 bg-sf-obsidian/95 px-2.5 py-1.5 text-[11px] shadow-2xl backdrop-blur-md">
                  <p className="font-semibold text-white">{node.label}</p>
                  <p className="text-[10px] text-slate-400">{node.subtitle}</p>
                </div>
              </Html>
            )}
          </group>
        );
      })}
    </group>
  );
};

export const GlobalSupplyGlobe: React.FC<{
  nodes: GlobeNode[];
  selectedId?: string | null;
  onSelectNode?: (node: GlobeNode) => void;
  heightClass?: string;
}> = ({ nodes, selectedId, onSelectNode, heightClass = 'h-[360px]' }) => {
  const { dpr, animationsEnabled } = usePerformance();
  const controlsRef = useRef<OrbitControlsImpl | null>(null);
  const [interacting, setInteracting] = useState(false);
  const [resetSignal, setResetSignal] = useState(0);

  return (
    <div
      className={`relative w-full overflow-hidden rounded-xl border border-slate-400/15 bg-sf-obsidian ${heightClass}`}
      onDoubleClick={() => setResetSignal((s) => s + 1)}
    >
      <WebGLGuard
        title="Global Supply Chain Globe"
        subtitle="Drag 360° and click warehouse or supplier markers."
        fallbackMode="globe"
      >
        {(active) => (
          <Canvas
            dpr={dpr}
            frameloop={active ? 'always' : 'demand'}
            camera={{ position: DEFAULT_CAM, fov: 38 }}
            gl={{ antialias: true, alpha: true }}
            className="cursor-grab active:cursor-grabbing"
          >
            <IndustrialStudio keyPosition={[6, 6, 7]} keyIntensity={1.8} ambientIntensity={0.45} envIntensity={0.55} />
            <GlobeContent
              nodes={nodes}
              selectedId={selectedId}
              onSelectNode={onSelectNode}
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
              minDistance={3.0}
              maxDistance={8.0}
              minPolarAngle={0.2}
              maxPolarAngle={Math.PI - 0.2}
              autoRotate={animationsEnabled && !selectedId && !interacting}
              autoRotateSpeed={0.35}
              onUserInteractChange={setInteracting}
            />
          </Canvas>
        )}
      </WebGLGuard>
      <ResetViewOverlay
        onReset={() => setResetSignal((s) => s + 1)}
        hint="Drag 360° · Scroll zoom · Click markers"
      />
    </div>
  );
};
