import React, { useMemo, useRef, useState } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { Html } from '@react-three/drei';
import type { OrbitControls as OrbitControlsImpl } from 'three-stdlib';
import * as THREE from 'three';
import { usePerformance } from '../context/PerformanceContext';
import { INDUSTRIAL_COLORS, PBR_PRESETS, getConcreteFloorTexture } from './designSystem';
import { IndustrialStudio } from './IndustrialStudio';
import { CameraResetBridge, OrbitRig, ResetViewOverlay } from './OrbitRig';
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

const DEFAULT_CAM: [number, number, number] = [10.5, 7.6, 12.2];
const DEFAULT_TARGET: [number, number, number] = [0, 1.3, 0];

const RollerConveyor: React.FC<{ animate: boolean }> = ({ animate }) => {
  const cartonsRef = useRef<THREE.Group>(null);
  const initialZ = useMemo(() => [-5.2, -2.6, 0, 2.6, 5.2], []);

  useFrame(({ clock }) => {
    if (!cartonsRef.current || !animate) return;
    const t = clock.getElapsedTime() * 0.65;
    cartonsRef.current.children.forEach((child, idx) => {
      const z = (((initialZ[idx] + t + 6.5) % 13) + 13) % 13 - 6.5;
      child.position.z = z;
    });
  });

  return (
    <group position={[0, 0, 0]}>
      {/* Conveyor steel bed */}
      <mesh receiveShadow castShadow position={[0, 0.44, 0]}>
        <boxGeometry args={[1.28, 0.1, 13.6]} />
        <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
      </mesh>
      {/* Side guardrails */}
      {[-0.66, 0.66].map((x) => (
        <mesh key={x} castShadow position={[x, 0.54, 0]}>
          <boxGeometry args={[0.05, 0.12, 13.6]} />
          <meshStandardMaterial {...PBR_PRESETS.galvanizedSteel} />
        </mesh>
      ))}
      {/* Support legs */}
      {[-5.5, -2.75, 0, 2.75, 5.5].map((z) =>
        [-0.56, 0.56].map((x) => (
          <mesh key={`leg-${z}-${x}`} position={[x, 0.22, z]}>
            <boxGeometry args={[0.07, 0.44, 0.07]} />
            <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
          </mesh>
        ))
      )}
      {/* Drive motor housing */}
      <mesh castShadow position={[0.85, 0.38, 0]}>
        <cylinderGeometry args={[0.14, 0.14, 0.34, 14]} />
        <meshStandardMaterial {...PBR_PRESETS.rackOrange} />
      </mesh>
      {/* Moving cardboard cartons */}
      <group ref={cartonsRef}>
        {initialZ.map((z, i) => (
          <group key={i} position={[0, 0.68, z]}>
            <mesh castShadow>
              <boxGeometry args={[0.64, 0.38, 0.64]} />
              <meshStandardMaterial {...PBR_PRESETS.cardboard} />
            </mesh>
            {/* Packing tape strip */}
            <mesh position={[0, 0.192, 0]}>
              <boxGeometry args={[0.12, 0.006, 0.64]} />
              <meshStandardMaterial color="#D6C5AE" roughness={0.6} />
            </mesh>
          </group>
        ))}
      </group>
    </group>
  );
};

const WarehouseStructure: React.FC = () => {
  const floorTex = useMemo(() => getConcreteFloorTexture(), []);
  return (
    <group>
      {/* Sealed industrial concrete slab */}
      <mesh rotation={[-Math.PI / 2, 0, 0]} position={[0, -0.01, 0]} receiveShadow>
        <planeGeometry args={[28, 22]} />
        <meshStandardMaterial map={floorTex} roughness={0.88} metalness={0.08} />
      </mesh>

      {/* Painted safety aisle striping flanking conveyor */}
      {[-1.35, 1.35].map((x) => (
        <mesh key={x} rotation={[-Math.PI / 2, 0, 0]} position={[x, 0.004, 0]}>
          <planeGeometry args={[0.09, 15.5]} />
          <meshStandardMaterial color={INDUSTRIAL_COLORS.rackBeamOrange} roughness={0.7} />
        </mesh>
      ))}

      {/* Perimeter Steel I-Beam Columns & Overhead Roof Trusses */}
      {[-5.5, 0, 5.5].map((z) => (
        <group key={z}>
          {[-10.2, 10.2].map((x) => (
            <group key={x} position={[x, 0, z]}>
              <mesh castShadow position={[0, 2.75, 0]}>
                <boxGeometry args={[0.24, 5.5, 0.24]} />
                <meshStandardMaterial {...PBR_PRESETS.charcoalSteel} />
              </mesh>
              <mesh position={[0, 0.04, 0]}>
                <boxGeometry args={[0.42, 0.08, 0.42]} />
                <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
              </mesh>
            </group>
          ))}
          {/* Overhead roof steel truss girder */}
          <mesh position={[0, 5.42, z]}>
            <boxGeometry args={[20.6, 0.22, 0.18]} />
            <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
          </mesh>
          {/* High-bay industrial LED fixture */}
          <mesh position={[0, 5.26, z]}>
            <boxGeometry args={[1.4, 0.08, 0.28]} />
            <meshStandardMaterial color="#E2E8F0" emissive="#E2E8F0" emissiveIntensity={0.85} />
          </mesh>
        </group>
      ))}
    </group>
  );
};

const PalletRackBay: React.FC<{
  slot: TwinSlot;
  position: [number, number, number];
  selected: boolean;
  onSelect: (slot: TwinSlot) => void;
}> = ({ slot, position, selected, onSelect }) => {
  const [hovered, setHovered] = useState(false);

  const statusColor =
    slot.availableQty <= 0
      ? INDUSTRIAL_COLORS.criticalRed
      : slot.availableQty <= slot.reorderThreshold
        ? INDUSTRIAL_COLORS.industrialOrange
        : INDUSTRIAL_COLORS.healthyEmerald;

  // Map availableQty into realistic carton count (0..6 across 2 levels)
  const capRef = Math.max(slot.reorderThreshold * 2.5, 24);
  const cartonCount =
    slot.availableQty <= 0
      ? 0
      : Math.min(6, Math.max(1, Math.round((slot.availableQty / capRef) * 6)));

  const cartonOffsets: Array<[number, number, number]> = [
    [-0.36, 0.42, -0.22],
    [0.36, 0.42, -0.22],
    [-0.36, 0.42, 0.22],
    [0.36, 0.42, 0.22],
    [-0.34, 1.72, 0],
    [0.34, 1.72, 0],
  ];

  return (
    <group position={position}>
      {/* Galvanized steel rack uprights */}
      {[-0.98, 0.98].map((x) =>
        [-0.68, 0.68].map((z) => (
          <mesh key={`up-${x}-${z}`} castShadow position={[x, 1.65, z]}>
            <boxGeometry args={[0.08, 3.3, 0.08]} />
            <meshStandardMaterial {...PBR_PRESETS.galvanizedSteel} />
          </mesh>
        ))
      )}

      {/* Authentic industrial orange horizontal load beams (2 shelf levels + top tie) */}
      {[0.18, 1.48, 2.78].map((y) => (
        <group key={y} position={[0, y, 0]}>
          {[-0.68, 0.68].map((z) => (
            <mesh key={z} castShadow position={[0, 0, z]}>
              <boxGeometry args={[1.98, 0.1, 0.06]} />
              <meshStandardMaterial {...PBR_PRESETS.rackOrange} />
            </mesh>
          ))}
          {/* Wire mesh deck */}
          <mesh receiveShadow position={[0, 0.055, 0]}>
            <boxGeometry args={[1.88, 0.03, 1.32]} />
            <meshStandardMaterial {...PBR_PRESETS.anodizedGraphite} />
          </mesh>
        </group>
      ))}

      {/* Clickable hit volume + EUR Wooden Pallets & Stacked Cartons */}
      <group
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
        {/* Lower & upper EUR wooden pallets */}
        <mesh castShadow receiveShadow position={[0, 0.27, 0]}>
          <boxGeometry args={[1.55, 0.09, 1.1]} />
          <meshStandardMaterial {...PBR_PRESETS.palletWood} />
        </mesh>
        {(cartonCount > 4 || slot.reservedQty > 0) && (
          <mesh castShadow receiveShadow position={[0, 1.57, 0]}>
            <boxGeometry args={[1.55, 0.09, 1.1]} />
            <meshStandardMaterial {...PBR_PRESETS.palletWood} />
          </mesh>
        )}

        {/* Stacked corrugated cartons proportional to real availableQty */}
        {cartonOffsets.slice(0, cartonCount).map(([cx, cy, cz], idx) => (
          <mesh key={idx} castShadow position={[cx, cy + 0.14, cz]}>
            <boxGeometry args={[0.58, 0.42, 0.42]} />
            <meshStandardMaterial {...PBR_PRESETS.cardboard} />
          </mesh>
        ))}

        {/* Blue-strapped reserved staging crate when reservedQty > 0 */}
        {slot.reservedQty > 0 && (
          <group position={[0, 1.88, 0.34]}>
            <mesh castShadow>
              <boxGeometry args={[0.52, 0.38, 0.38]} />
              <meshStandardMaterial color="#1E3A5F" metalness={0.3} roughness={0.65} />
            </mesh>
            <mesh position={[0, 0, 0]}>
              <boxGeometry args={[0.54, 0.06, 0.4]} />
              <meshStandardMaterial color="#3B82F6" emissive="#3B82F6" emissiveIntensity={0.6} />
            </mesh>
          </group>
        )}
      </group>

      {/* Restrained status placard on top front beam */}
      <mesh position={[0, 2.9, 0.72]}>
        <boxGeometry args={[1.2, 0.07, 0.04]} />
        <meshStandardMaterial
          color={statusColor}
          emissive={statusColor}
          emissiveIntensity={selected || hovered ? 1.8 : 0.9}
        />
      </mesh>

      {/* Crisp selection wireframe */}
      {(selected || hovered) && (
        <mesh position={[0, 1.65, 0]}>
          <boxGeometry args={[2.12, 3.4, 1.56]} />
          <meshBasicMaterial
            color={selected ? INDUSTRIAL_COLORS.industrialOrange : '#94A3B8'}
            wireframe
            transparent
            opacity={selected ? 0.75 : 0.4}
          />
        </mesh>
      )}

      {(hovered || selected) && (
        <Html position={[0, 3.6, 0]} center style={{ pointerEvents: 'none' }}>
          <div className="whitespace-nowrap rounded-lg border border-slate-400/30 bg-sf-obsidian/95 px-2.5 py-1.5 text-[11px] shadow-2xl backdrop-blur-md">
            <p className="font-mono font-semibold text-white">{slot.sku}</p>
            <p className="text-[10px] text-slate-300">
              Avail: <strong className="text-emerald-300">{slot.availableQty}</strong> · Res:{' '}
              <strong className="text-blue-300">{slot.reservedQty}</strong>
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
  const { dpr, animationsEnabled, effectiveQuality } = usePerformance();
  const controlsRef = useRef<OrbitControlsImpl | null>(null);
  const [resetSignal, setResetSignal] = useState(0);

  const placements = useMemo(() => {
    const capped = slots.slice(0, 16);
    return capped.map((slot, idx) => {
      const side = idx % 2 === 0 ? -1 : 1;
      const aisleRow = Math.floor(idx / 2);
      const col = aisleRow % 4;
      const depthLane = Math.floor(aisleRow / 4);
      const x = side * (3.3 + depthLane * 3.15);
      const z = (col - 1.5) * 3.05;
      return { slot, position: [x, 0, z] as [number, number, number] };
    });
  }, [slots]);

  return (
    <div
      className={`relative w-full overflow-hidden rounded-xl border border-slate-400/15 bg-sf-obsidian ${heightClass}`}
      onDoubleClick={() => setResetSignal((s) => s + 1)}
    >
      <WebGLGuard
        title="3D Warehouse Digital Twin"
        subtitle="Orbit, zoom, and click any pallet rack bay to inspect live inventory."
        fallbackMode="warehouse"
      >
        {(active) => (
          <Canvas
            shadows={effectiveQuality !== 'low'}
            dpr={dpr}
            frameloop={active ? 'always' : 'demand'}
            camera={{ position: DEFAULT_CAM, fov: 40 }}
            gl={{ antialias: true }}
            className="cursor-grab active:cursor-grabbing"
          >
            <color attach="background" args={[INDUSTRIAL_COLORS.obsidianBg]} />
            <fog attach="fog" args={[INDUSTRIAL_COLORS.obsidianBg, 20, 42]} />
            <IndustrialStudio keyPosition={[10, 14, 10]} keyIntensity={1.6} envIntensity={0.6} />

            <WarehouseStructure />
            <RollerConveyor animate={animationsEnabled} />

            {placements.map(({ slot, position }) => (
              <PalletRackBay
                key={slot.id}
                slot={slot}
                position={position}
                selected={selectedSlotId === slot.id}
                onSelect={(s) => onSelectSlot?.(s)}
              />
            ))}

            {placements.length === 0 && (
              <Html position={[0, 2.2, 0]} center>
                <div className="rounded-xl border border-slate-400/20 bg-sf-graphite/90 px-4 py-2.5 text-center text-xs text-slate-300 backdrop-blur-md">
                  No stock records yet in this warehouse. Use <strong>Adjust Stock</strong> to populate bays.
                </div>
              </Html>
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
              enablePan
              enableZoom
              minDistance={5}
              maxDistance={25}
              maxPolarAngle={Math.PI * 0.48}
            />
          </Canvas>
        )}
      </WebGLGuard>
      <ResetViewOverlay
        onReset={() => setResetSignal((s) => s + 1)}
        hint="Drag 360° · Right-drag pan · Click bay"
      />
    </div>
  );
};
