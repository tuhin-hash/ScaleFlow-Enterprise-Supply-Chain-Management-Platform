import React, { useCallback, useRef } from 'react';
import { OrbitControls } from '@react-three/drei';
import { useThree } from '@react-three/fiber';
import { RotateCcw } from 'lucide-react';
import type { OrbitControls as OrbitControlsImpl } from 'three-stdlib';
import * as THREE from 'three';

interface OrbitRigProps {
  controlsRef: React.RefObject<OrbitControlsImpl>;
  defaultPosition: [number, number, number];
  defaultTarget?: [number, number, number];
  enablePan?: boolean;
  enableZoom?: boolean;
  minDistance?: number;
  maxDistance?: number;
  minPolarAngle?: number;
  maxPolarAngle?: number;
  autoRotate?: boolean;
  autoRotateSpeed?: number;
  onUserInteractChange?: (interacting: boolean) => void;
}

export const OrbitRig: React.FC<OrbitRigProps> = ({
  controlsRef,
  defaultTarget = [0, 0, 0],
  enablePan = false,
  enableZoom = true,
  minDistance = 3,
  maxDistance = 16,
  minPolarAngle = 0.15,
  maxPolarAngle = Math.PI * 0.48,
  autoRotate = false,
  autoRotateSpeed = 0.45,
  onUserInteractChange,
}) => {
  return (
    <OrbitControls
      ref={controlsRef}
      target={defaultTarget}
      enableDamping
      dampingFactor={0.06}
      enablePan={enablePan}
      enableZoom={enableZoom}
      minDistance={minDistance}
      maxDistance={maxDistance}
      minPolarAngle={minPolarAngle}
      maxPolarAngle={maxPolarAngle}
      autoRotate={autoRotate}
      autoRotateSpeed={autoRotateSpeed}
      onStart={() => onUserInteractChange?.(true)}
      onEnd={() => onUserInteractChange?.(false)}
    />
  );
};

export const CameraResetBridge: React.FC<{
  controlsRef: React.RefObject<OrbitControlsImpl>;
  defaultPosition: [number, number, number];
  defaultTarget?: [number, number, number];
  resetSignal: number;
}> = ({ controlsRef, defaultPosition, defaultTarget = [0, 0, 0], resetSignal }) => {
  const { camera } = useThree();
  const prevSignal = useRef(resetSignal);

  if (prevSignal.current !== resetSignal) {
    prevSignal.current = resetSignal;
    camera.position.set(...defaultPosition);
    if (controlsRef.current) {
      controlsRef.current.target.set(...defaultTarget);
      controlsRef.current.update();
    } else {
      camera.lookAt(new THREE.Vector3(...defaultTarget));
    }
  }
  return null;
};

export const ResetViewOverlay: React.FC<{
  onReset: () => void;
  hint?: string;
}> = ({ onReset, hint = 'Drag 360° · Double-click to reset' }) => {
  const handleReset = useCallback(
    (e: React.MouseEvent) => {
      e.stopPropagation();
      onReset();
    },
    [onReset]
  );

  return (
    <div className="pointer-events-none absolute inset-x-3 bottom-3 z-10 flex items-center justify-between gap-2">
      <span className="rounded-md border border-slate-400/15 bg-sf-obsidian/80 px-2.5 py-1 font-mono text-[10px] tracking-wide text-slate-400 backdrop-blur-md">
        {hint}
      </span>
      <button
        type="button"
        onClick={handleReset}
        className="pointer-events-auto inline-flex items-center gap-1.5 rounded-md border border-slate-400/20 bg-sf-charcoal/85 px-2.5 py-1 font-mono text-[10px] font-medium text-slate-200 backdrop-blur-md transition hover:border-sf-orange/60 hover:text-white"
        title="Reset 3D camera view"
      >
        <RotateCcw className="h-3 w-3 text-sf-orange" /> Reset View
      </button>
    </div>
  );
};
