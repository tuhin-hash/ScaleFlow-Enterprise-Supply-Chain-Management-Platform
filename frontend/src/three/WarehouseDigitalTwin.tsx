import React, { useMemo, useRef, useState } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { Html, OrbitControls } from '@react-three/drei';
import * as THREE from 'three';
import { usePerformance } from '../context/PerformanceContext';
import { WebGLGuard } from './WebGLGuard';

export interface TwinSlot {
  id: string;
  productId: string;
  sku: string;
  productName: string;
  warehouseId: string;
  availableQty: number;
  reservedQty: number;
  reorderThreshold: number;
}

const MovingConveyorCrates: React.FC<{ animate: boolean }> = ({ animate }) => {
  const groupRef = useRef<THREE.Group>(null);
  const cratePositions = useMemo(() => [-5, -2.5, 0, 2.5, 5], []);

  useFrame(({ clock }) => {
    if (!groupRef.current || !animate) return;
    const t = clock.getElapsedTime() * 1.1;
    groupRef.current.children.forEach((child, idx) => {
      const z = (((cratePositions[idx] + t + 6) % 12) + 12) % 12 - 6;
      child.position.z = z;
    });
  });

  return (
    <group ref={groupRef}>
      {cratePositions.map((z, i) => (
        <group key={i} position={[0, 0.56, z]}>
          <mesh>
            <boxGeometry args={[0.72, 0.44, 0.72]} />
            <meshStandardMaterial color={i % 2 === 0 ? '#2D3A4F' : '#3C4A60'} metalness={0.45} roughness={0.5} />
          </mesh>
          <mesh position={[0, 0.23, 0]}>
            <boxGeometry args={[0.5, 0.03, 0.14]} />
            <meshStandardMaterial color="#FF6B1A" emissive="#FF6B1A" emissiveIntensity={1.2} />
          </mesh>
        </group>
      ))}
    </group>
  );
};

const RackBay: React.FC<{
  slot: TwinSlot;
  position: [number, number, number];
  selected: boolean;
  onSelect: (slot: TwinSlot) => void;
}> = ({ slot, position, selected, onSelect }) => {
  const [hovered, setHovered] = useState(false);

  const statusColor =
    slot.availableQty <= 0
      ? '#EF4444'
      : slot.availableQty <= slot.reorderThreshold
        ? '#FF6B1A'
        : '#10B981';

  const ratio = Math.min(1, Math.max(0.14, slot.availableQty / Math.max(slot.reorderThreshold * 2.5, 25)));
  const boxHeight = 0.4 + ratio * 1.9;

  return (
    <group position={position}>
      {/* Steel rack uprights */}
      {[-0.95, 0.95].map((x) =>
        [-0.7, 0.7].map((z) => (
          <mesh key={`${x}-${z}`} position={[x, 1.55, z]}>
            <boxGeometry args={[0.08, 3.1, 0.08]} />
            <meshStandardMaterial color="#334155" metalness={0.85} roughness={0.3} />
          </mesh>
        ))
      )}
      {/* Shelf deck plates */}
      {[0.25, 1.55, 2.85].map((y) => (
        <mesh key={y} position={[0, y, 0]}>
          <boxGeometry args={[1.95, 0.07, 1.48]} />
          <meshStandardMaterial color="#1E293B" metalness={0.78} roughness={0.4} />
        </mesh>
      ))}

      {/* Pallet cargo stack scaled by real available quantity */}
      <mesh
        position={[0, 0.29 + boxHeight / 2, 0]}
        onClick={(e) => {
          e.stopPropagation();
          onSelect(slot);
        }}
        onPointerOver={(e) => {
          e.stopPropagation();
          setHovered(true);
          document.body.style.cursor = 'pointer';
        }}
        onPointerOut={() => {
          setHovered(false);
          document.body.style.cursor = 'auto';
        }}
      >
        <boxGeometry args={[1.5, boxHeight, 1.05]} />
        <meshStandardMaterial
          color={selected ? '#2A3B54' : hovered ? '#243248' : '#182233'}
          metalness={0.55}
          roughness={0.42}
        />
      </mesh>

      {/* Reserved quantity amber top cap if any stock is reserved */}
      {slot.reservedQty > 0 && (
        <mesh position={[0, 0.34 + boxHeight, 0]}>
          <boxGeometry args={[1.25, 0.16, 0.85]} />
          <meshStandardMaterial color="#3B82F6" emissive="#3B82F6" emissiveIntensity={0.9} />
        </mesh>
      )}

      {/* Emissive status strip on top header beam */}
      <mesh position={[0, 2.93, 0.72]}>
        <boxGeometry args={[1.5, 0.08, 0.06]} />
        <meshStandardMaterial
          color={statusColor}
          emissive={statusColor}
          emissiveIntensity={selected || hovered ? 2.4 : 1.5}
          toneMapped={false}
        />
      </mesh>

      {/* Selection halo */}
      {(selected || hovered) && (
        <mesh position={[0, 1.55, 0]}>
          <boxGeometry args={[2.12, 3.2, 1.65]} />
          <meshBasicMaterial
            color={selected ? '#FF6B1A' : '#00D4FF'}
            wireframe
            transparent
            opacity={selected ? 0.85 : 0.45}
          />
        </mesh>
      )}

      {(hovered || selected) && (
        <Html position={[0, 3.55, 0]} center style={{ pointerEvents: 'none' }}>
          <div className="whitespace-nowrap rounded-lg border border-slate-400/30 bg-sf-obsidian/95 px-2.5 py-1.5 text-[11px] shadow-2xl backdrop-blur-md">
            <p className="font-mono font-semibold text-white">{slot.sku}</p>
            <p className="text-[10px] text-slate-300">
              Avail: <strong className="text-emerald-300">{slot.availableQty}</strong> · Res:{' '}
              <strong className="text-cyan-300">{slot.reservedQty}</strong>
            </p>
          </div>
        </Html>
      )}
    </group>
  );
};

export const WarehouseDigitalTwin: React.FC<{
  slots: TwinSlot[];
  selectedSlotId?: string | null;
  onSelectSlot?: (slot: TwinSlot) => void;
  heightClass?: string;
}> = ({ slots, selectedSlotId, onSelectSlot, heightClass = 'h-[430px]' }) => {
  const { dpr, animationsEnabled } = usePerformance();

  const placements = useMemo(() => {
    const capped = slots.slice(0, 16);
    return capped.map((slot, idx) => {
      const side = idx % 2 === 0 ? -1 : 1;
      const aisleRow = Math.floor(idx / 2);
      const col = aisleRow % 4;
      const depthLane = Math.floor(aisleRow / 4);
      const x = side * (3.2 + depthLane * 3.1);
      const z = (col - 1.5) * 2.95;
      return { slot, position: [x, 0, z] as [number, number, number] };
    });
  }, [slots]);

  return (
    <div className={`relative w-full overflow-hidden rounded-xl border border-slate-400/15 bg-sf-obsidian ${heightClass}`}>
      <WebGLGuard
        title="3D Warehouse Digital Twin"
        subtitle="Rotate, zoom, and click any storage bay to inspect real inventory."
        fallbackMode="warehouse"
      >
        {(active) => (
          <Canvas
            dpr={dpr}
            frameloop={active ? 'always' : 'demand'}
            camera={{ position: [9.5, 7.2, 11.2], fov: 42 }}
            gl={{ antialias: true }}
            className="cursor-grab active:cursor-grabbing"
          >
            <color attach="background" args={['#07090D']} />
            <fog attach="fog" args={['#07090D', 18, 38]} />
            <ambientLight intensity={0.45} color="#cbd5e1" />
            <directionalLight position={[10, 14, 10]} intensity={1.4} color="#ffffff" />
            <pointLight position={[0, 6, 0]} intensity={1.4} color="#00D4FF" distance={22} />
            <pointLight position={[-6, 4, 6]} intensity={1.0} color="#FF6B1A" distance={16} />

            {/* Industrial concrete floor */}
            <mesh rotation={[-Math.PI / 2, 0, 0]} position={[0, -0.02, 0]}>
              <planeGeometry args={[28, 22]} />
              <meshStandardMaterial color="#0E121A" metalness={0.35} roughness={0.78} />
            </mesh>
            <gridHelper args={[26, 26, '#1E293B', '#141B26']} position={[0, 0.005, 0]} />

            {/* Central conveyor belt */}
            <group position={[0, 0, 0]}>
              <mesh position={[0, 0.28, 0]}>
                <boxGeometry args={[1.35, 0.14, 13.5]} />
                <meshStandardMaterial color="#1E293B" metalness={0.75} roughness={0.38} />
              </mesh>
              <mesh position={[0.7, 0.31, 0]}>
                <boxGeometry args={[0.05, 0.08, 13.5]} />
                <meshStandardMaterial color="#00D4FF" emissive="#00D4FF" emissiveIntensity={1.1} />
              </mesh>
              <mesh position={[-0.7, 0.31, 0]}>
                <boxGeometry args={[0.05, 0.08, 13.5]} />
                <meshStandardMaterial color="#00D4FF" emissive="#00D4FF" emissiveIntensity={1.1} />
              </mesh>
              <MovingConveyorCrates animate={animationsEnabled} />
            </group>

            {/* Rack bays populated from real inventory */}
            {placements.map(({ slot, position }) => (
              <RackBay
                key={slot.id}
                slot={slot}
                position={position}
                selected={selectedSlotId === slot.id}
                onSelect={(s) => onSelectSlot?.(s)}
              />
            ))}

            {/* Empty decorative frame if no stock assigned yet */}
            {placements.length === 0 && (
              <Html position={[0, 2.2, 0]} center>
                <div className="rounded-xl border border-slate-400/20 bg-sf-graphite/90 px-4 py-2.5 text-center text-xs text-slate-300 backdrop-blur-md">
                  No stock records yet in this warehouse. Use <strong>Adjust Stock</strong> to populate bays.
                </div>
              </Html>
            )}

            <OrbitControls
              enablePan
              enableZoom
              minDistance={5}
              maxDistance={24}
              maxPolarAngle={Math.PI * 0.48}
            />
          </Canvas>
        )}
      </WebGLGuard>
    </div>
  );
};
