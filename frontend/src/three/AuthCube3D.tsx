import React, { useRef } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { OrbitControls } from '@react-three/drei';
import * as THREE from 'three';
import { usePerformance } from '../context/PerformanceContext';
import { WebGLGuard } from './WebGLGuard';

const SecurityCore: React.FC<{ animate: boolean }> = ({ animate }) => {
  const outer = useRef<THREE.Mesh>(null);
  const inner = useRef<THREE.Mesh>(null);
  const ring = useRef<THREE.Mesh>(null);

  useFrame((_, delta) => {
    if (!animate) return;
    const dt = Math.min(delta, 0.05);
    if (outer.current) {
      outer.current.rotation.x += dt * 0.25;
      outer.current.rotation.y += dt * 0.35;
    }
    if (inner.current) {
      inner.current.rotation.y -= dt * 0.55;
    }
    if (ring.current) {
      ring.current.rotation.z += dt * 0.4;
    }
  });

  return (
    <group>
      <mesh ref={outer}>
        <octahedronGeometry args={[1.45, 0]} />
        <meshStandardMaterial color="#182235" metalness={0.85} roughness={0.22} wireframe />
      </mesh>
      <mesh ref={inner}>
        <dodecahedronGeometry args={[0.82, 0]} />
        <meshStandardMaterial color="#0F172A" metalness={0.9} roughness={0.18} />
      </mesh>
      <mesh ref={ring} rotation={[Math.PI / 3, 0, 0]}>
        <torusGeometry args={[1.72, 0.03, 12, 64]} />
        <meshStandardMaterial color="#FF6B1A" emissive="#FF6B1A" emissiveIntensity={1.6} toneMapped={false} />
      </mesh>
      <mesh rotation={[-Math.PI / 3, Math.PI / 4, 0]}>
        <torusGeometry args={[1.95, 0.018, 12, 64]} />
        <meshStandardMaterial color="#00D4FF" emissive="#00D4FF" emissiveIntensity={1.5} toneMapped={false} />
      </mesh>
    </group>
  );
};

export const AuthCube3D: React.FC = () => {
  const { dpr, animationsEnabled } = usePerformance();
  return (
    <WebGLGuard title="ScaleFlow Auth Core" fallbackMode="core">
      {(active) => (
        <Canvas
          dpr={dpr}
          frameloop={active ? 'always' : 'demand'}
          camera={{ position: [0, 0, 5.2], fov: 40 }}
          gl={{ antialias: true, alpha: true }}
          className="cursor-grab active:cursor-grabbing"
        >
          <ambientLight intensity={0.4} />
          <directionalLight position={[4, 4, 5]} intensity={1.6} />
          <pointLight position={[-3, 2, 3]} intensity={1.4} color="#00D4FF" />
          <pointLight position={[3, -2, 2]} intensity={1.5} color="#FF6B1A" />
          <SecurityCore animate={animationsEnabled} />
          <OrbitControls enablePan={false} enableZoom={false} />
        </Canvas>
      )}
    </WebGLGuard>
  );
};
