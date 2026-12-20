import React, { useMemo, useRef, useState } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { Html, OrbitControls } from '@react-three/drei';
import * as THREE from 'three';
import { usePerformance } from '../context/PerformanceContext';
import { buildArcCurve, GlobeNode, latLngToVec3 } from './geo';
import { WebGLGuard } from './WebGLGuard';

const GLOBE_RADIUS = 1.95;

interface GlobeSceneProps {
  nodes: GlobeNode[];
  selectedId?: string | null;
  onSelectNode?: (node: GlobeNode) => void;
  animate: boolean;
}

const TravelingBeacon: React.FC<{
  curve: THREE.QuadraticBezierCurve3;
  speed: number;
  offset: number;
  color: string;
  animate: boolean;
}> = ({ curve, speed, offset, color, animate }) => {
  const ref = useRef<THREE.Mesh>(null);
  useFrame(({ clock }) => {
    if (!ref.current) return;
    const t = animate ? (clock.getElapsedTime() * speed + offset) % 1 : 0.45;
    ref.current.position.copy(curve.getPoint(t));
  });
  return (
    <mesh ref={ref}>
      <sphereGeometry args={[0.036, 10, 10]} />
      <meshBasicMaterial color={color} toneMapped={false} />
    </mesh>
  );
};

const GlobeContent: React.FC<GlobeSceneProps> = ({
  nodes,
  selectedId,
  onSelectNode,
  animate,
}) => {
  const globeRef = useRef<THREE.Group>(null);
  const [hoveredId, setHoveredId] = useState<string | null>(null);

  const markerPositions = useMemo(
    () =>
      nodes.map((node) => ({
        node,
        pos: latLngToVec3(node.lat, node.lng, GLOBE_RADIUS + 0.035),
      })),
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
          color: idx % 2 === 0 ? '#00D4FF' : '#FF6B1A',
          offset: (idx * 0.23) % 1,
        });
      });
    } else {
      for (let i = 0; i < Math.min(markerPositions.length - 1, 8); i++) {
        pairs.push({
          start: markerPositions[i].pos,
          end: markerPositions[(i + 1) % markerPositions.length].pos,
          color: i % 2 === 0 ? '#00D4FF' : '#FF6B1A',
          offset: (i * 0.31) % 1,
        });
      }
    }

    return pairs.map((p) => {
      const curve = buildArcCurve(p.start, p.end, GLOBE_RADIUS);
      const geometry = new THREE.TubeGeometry(curve, 32, 0.011, 6, false);
      return { curve, geometry, color: p.color, offset: p.offset };
    });
  }, [markerPositions]);

  return (
    <>
      <ambientLight intensity={0.45} color="#b4d2ff" />
      <directionalLight position={[6, 5, 6]} intensity={1.6} color="#ffffff" />
      <pointLight position={[-5, -2, -4]} intensity={1.2} color="#00D4FF" />
      <pointLight position={[4, 3, -3]} intensity={0.9} color="#FF6B1A" />

      <group ref={globeRef}>
        {/* Dark anodized core sphere */}
        <mesh>
          <sphereGeometry args={[GLOBE_RADIUS, 48, 36]} />
          <meshStandardMaterial color="#0E1420" metalness={0.78} roughness={0.34} />
        </mesh>

        {/* Geodesic wireframe overlay */}
        <mesh>
          <sphereGeometry args={[GLOBE_RADIUS + 0.012, 28, 18]} />
          <meshBasicMaterial color="#1E3A5F" wireframe transparent opacity={0.42} />
        </mesh>

        {/* Atmosphere rim shell */}
        <mesh>
          <sphereGeometry args={[GLOBE_RADIUS + 0.14, 36, 24]} />
          <meshBasicMaterial
            color="#00D4FF"
            transparent
            opacity={0.07}
            side={THREE.BackSide}
          />
        </mesh>

        {/* Equator & tilted telemetry rings */}
        <mesh rotation={[Math.PI / 2, 0, 0]}>
          <torusGeometry args={[GLOBE_RADIUS + 0.24, 0.008, 6, 80]} />
          <meshBasicMaterial color="#FF6B1A" transparent opacity={0.4} />
        </mesh>
        <mesh rotation={[Math.PI / 3.1, 0.4, 0]}>
          <torusGeometry args={[GLOBE_RADIUS + 0.36, 0.006, 6, 80]} />
          <meshBasicMaterial color="#00D4FF" transparent opacity={0.28} />
        </mesh>

        {/* Animated shipping arcs */}
        {arcs.map((arc, i) => (
          <group key={i}>
            <mesh geometry={arc.geometry}>
              <meshBasicMaterial color={arc.color} transparent opacity={0.45} />
            </mesh>
            <TravelingBeacon
              curve={arc.curve}
              speed={0.22 + (i % 3) * 0.06}
              offset={arc.offset}
              color={arc.color}
              animate={animate}
            />
          </group>
        ))}

        {/* Interactive location markers */}
        {markerPositions.map(({ node, pos }) => {
          const isSelected = selectedId === node.id;
          const isHovered = hoveredId === node.id;
          const color =
            node.kind === 'warehouse'
              ? '#FF6B1A'
              : node.status === 'INACTIVE' || node.status === 'SUSPENDED'
                ? '#F59E0B'
                : '#00D4FF';
          return (
            <group key={node.id} position={pos}>
              <mesh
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
                <sphereGeometry args={[isSelected ? 0.09 : isHovered ? 0.075 : 0.055, 16, 16]} />
                <meshStandardMaterial
                  color={color}
                  emissive={color}
                  emissiveIntensity={isSelected ? 2.4 : 1.7}
                  toneMapped={false}
                />
              </mesh>
              <mesh>
                <sphereGeometry args={[isSelected ? 0.14 : 0.095, 12, 12]} />
                <meshBasicMaterial color={color} transparent opacity={isSelected ? 0.35 : 0.2} />
              </mesh>
              {(isHovered || isSelected) && (
                <Html distanceFactor={8} style={{ pointerEvents: 'none' }}>
                  <div className="whitespace-nowrap rounded-lg border border-slate-400/25 bg-sf-obsidian/95 px-2.5 py-1.5 text-[11px] shadow-xl backdrop-blur-md">
                    <p className="font-semibold text-white">{node.label}</p>
                    <p className="text-[10px] text-slate-400">{node.subtitle}</p>
                  </div>
                </Html>
              )}
            </group>
          );
        })}
      </group>
    </>
  );
};

export const GlobalSupplyGlobe: React.FC<{
  nodes: GlobeNode[];
  selectedId?: string | null;
  onSelectNode?: (node: GlobeNode) => void;
  heightClass?: string;
}> = ({ nodes, selectedId, onSelectNode, heightClass = 'h-[360px]' }) => {
  const { dpr, animationsEnabled } = usePerformance();

  return (
    <div className={`relative w-full overflow-hidden rounded-xl ${heightClass}`}>
      <WebGLGuard
        title="Global Supply Chain Globe"
        subtitle="Drag to rotate 360° and click supplier or warehouse hubs."
        fallbackMode="globe"
      >
        {(active) => (
          <Canvas
            dpr={dpr}
            frameloop={active ? 'always' : 'demand'}
            camera={{ position: [0, 1.4, 5.4], fov: 40 }}
            gl={{ antialias: true, alpha: true }}
            className="cursor-grab active:cursor-grabbing"
          >
            <GlobeContent
              nodes={nodes}
              selectedId={selectedId}
              onSelectNode={onSelectNode}
              animate={animationsEnabled}
            />
            <OrbitControls
              enablePan={false}
              enableZoom
              minDistance={3.1}
              maxDistance={8.5}
              autoRotate={animationsEnabled && !selectedId}
              autoRotateSpeed={0.55}
            />
          </Canvas>
        )}
      </WebGLGuard>
    </div>
  );
};
