import React, { useMemo, useRef } from 'react';
import { Canvas, useFrame, useThree } from '@react-three/fiber';
import { OrbitControls } from '@react-three/drei';
import * as THREE from 'three';
import { usePerformance } from '../context/PerformanceContext';
import { WebGLGuard } from './WebGLGuard';

interface CoreSceneProps {
  scrollProgress: number;
  animationsEnabled: boolean;
  particleCount: number;
}

const OrbitalParticles: React.FC<{ count: number; animate: boolean }> = ({ count, animate }) => {
  const meshRef = useRef<THREE.InstancedMesh>(null);
  const dummy = useMemo(() => new THREE.Object3D(), []);
  const data = useMemo(() => {
    const arr: { radius: number; angle: number; y: number; speed: number; scale: number }[] = [];
    for (let i = 0; i < count; i++) {
      const seed = (i * 9301 + 49297) % 233280;
      const r1 = seed / 233280;
      const r2 = ((seed * 7 + 13) % 233280) / 233280;
      const r3 = ((seed * 17 + 29) % 233280) / 233280;
      arr.push({
        radius: 3.1 + r1 * 2.8,
        angle: r2 * Math.PI * 2,
        y: (r3 - 0.5) * 4.2,
        speed: 0.08 + r1 * 0.14,
        scale: 0.02 + r3 * 0.035,
      });
    }
    return arr;
  }, [count]);

  useFrame(({ clock }) => {
    const mesh = meshRef.current;
    if (!mesh) return;
    const t = animate ? clock.getElapsedTime() : 0;
    for (let i = 0; i < count; i++) {
      const p = data[i];
      const a = p.angle + t * p.speed;
      dummy.position.set(
        Math.cos(a) * p.radius,
        p.y + Math.sin(t * 0.6 + i) * 0.12,
        Math.sin(a) * p.radius
      );
      dummy.scale.setScalar(p.scale);
      dummy.updateMatrix();
      mesh.setMatrixAt(i, dummy.matrix);
    }
    mesh.instanceMatrix.needsUpdate = true;
  });

  return (
    <instancedMesh ref={meshRef} args={[undefined, undefined, count]}>
      <octahedronGeometry args={[1, 0]} />
      <meshBasicMaterial color="#00D4FF" transparent opacity={0.55} />
    </instancedMesh>
  );
};

const CargoNodes: React.FC<{ animate: boolean }> = ({ animate }) => {
  const groupRef = useRef<THREE.Group>(null);
  const pods = useMemo(
    () => [
      { radius: 2.35, offset: 0, color: '#FF6B1A', y: 0.15 },
      { radius: 2.35, offset: (Math.PI * 2) / 3, color: '#00D4FF', y: -0.1 },
      { radius: 2.35, offset: (Math.PI * 4) / 3, color: '#FF6B1A', y: 0.05 },
      { radius: 2.85, offset: 0.8, color: '#3B82F6', y: 0.45 },
      { radius: 2.85, offset: 0.8 + Math.PI, color: '#00D4FF', y: -0.45 },
    ],
    []
  );

  useFrame(({ clock }) => {
    if (!groupRef.current || !animate) return;
    groupRef.current.rotation.y = clock.getElapsedTime() * 0.28;
  });

  return (
    <group ref={groupRef}>
      {pods.map((pod, idx) => {
        const x = Math.cos(pod.offset) * pod.radius;
        const z = Math.sin(pod.offset) * pod.radius;
        return (
          <group key={idx} position={[x, pod.y, z]} rotation={[0, -pod.offset, 0]}>
            <mesh>
              <boxGeometry args={[0.38, 0.2, 0.22]} />
              <meshStandardMaterial color="#181F2C" metalness={0.85} roughness={0.22} />
            </mesh>
            <mesh position={[0, 0, 0.115]}>
              <boxGeometry args={[0.28, 0.05, 0.015]} />
              <meshStandardMaterial
                color={pod.color}
                emissive={pod.color}
                emissiveIntensity={1.6}
                toneMapped={false}
              />
            </mesh>
            <mesh position={[0, 0, -0.115]}>
              <boxGeometry args={[0.28, 0.05, 0.015]} />
              <meshStandardMaterial
                color={pod.color}
                emissive={pod.color}
                emissiveIntensity={1.6}
                toneMapped={false}
              />
            </mesh>
          </group>
        );
      })}
    </group>
  );
};

const CoreRig: React.FC<CoreSceneProps> = ({ scrollProgress, animationsEnabled, particleCount }) => {
  const outerRing = useRef<THREE.Group>(null);
  const midRing = useRef<THREE.Group>(null);
  const innerCore = useRef<THREE.Group>(null);
  const assembly = useRef<THREE.Group>(null);
  const { camera, pointer } = useThree();
  const basePos = useMemo(() => new THREE.Vector3(0, 0.8, 7.2), []);
  const targetPos = useMemo(() => new THREE.Vector3(), []);

  useFrame(({ clock }, delta) => {
    const dt = Math.min(delta, 0.05);
    const t = clock.getElapsedTime();

    if (animationsEnabled) {
      if (outerRing.current) outerRing.current.rotation.z += dt * 0.14;
      if (midRing.current) {
        midRing.current.rotation.x += dt * 0.2;
        midRing.current.rotation.y -= dt * 0.18;
      }
      if (innerCore.current) {
        innerCore.current.rotation.y += dt * 0.35;
        innerCore.current.position.y = Math.sin(t * 1.4) * 0.08;
      }
    }

    if (assembly.current) {
      const targetRotX = pointer.y * 0.12 + scrollProgress * 0.32;
      const targetRotY = pointer.x * 0.18 + scrollProgress * 1.2;
      assembly.current.rotation.x = THREE.MathUtils.lerp(assembly.current.rotation.x, targetRotX, 0.05);
      assembly.current.rotation.y = THREE.MathUtils.lerp(assembly.current.rotation.y, targetRotY, 0.05);
    }

    // Subtle scroll-linked zoom & elevation
    targetPos.set(
      basePos.x + scrollProgress * 0.8,
      basePos.y + scrollProgress * 0.9,
      basePos.z - scrollProgress * 1.6
    );
    camera.position.lerp(targetPos, 0.03);
  });

  const strutAngles = useMemo(() => [0, 1, 2, 3, 4, 5].map((i) => (i * Math.PI) / 3), []);

  return (
    <>
      <ambientLight intensity={0.35} color="#a6c8ff" />
      <directionalLight position={[6, 8, 6]} intensity={1.8} color="#ffffff" />
      <pointLight position={[-4, 2, 4]} intensity={1.6} color="#00D4FF" distance={14} />
      <pointLight position={[4, -2, 3]} intensity={1.9} color="#FF6B1A" distance={14} />

      <group ref={assembly}>
        {/* Central machined titanium hub */}
        <group ref={innerCore}>
          <mesh>
            <icosahedronGeometry args={[0.92, 1]} />
            <meshStandardMaterial
              color="#1A2232"
              metalness={0.88}
              roughness={0.18}
              flatShading
            />
          </mesh>
          <mesh>
            <icosahedronGeometry args={[0.96, 1]} />
            <meshBasicMaterial color="#00D4FF" wireframe transparent opacity={0.35} />
          </mesh>
          <mesh>
            <sphereGeometry args={[0.52, 24, 24]} />
            <meshStandardMaterial
              color="#FF6B1A"
              emissive="#FF6B1A"
              emissiveIntensity={1.9}
              roughness={0.2}
              metalness={0.5}
              toneMapped={false}
            />
          </mesh>
        </group>

        {/* Inner counter-rotating gyroscopic ring */}
        <group ref={midRing} rotation={[0.6, 0.3, 0]}>
          <mesh>
            <torusGeometry args={[1.65, 0.075, 16, 64]} />
            <meshStandardMaterial color="#273247" metalness={0.9} roughness={0.22} />
          </mesh>
          <mesh rotation={[Math.PI / 2, 0, 0]}>
            <torusGeometry args={[1.65, 0.018, 8, 64]} />
            <meshStandardMaterial
              color="#00D4FF"
              emissive="#00D4FF"
              emissiveIntensity={1.7}
              toneMapped={false}
            />
          </mesh>
        </group>

        {/* Outer industrial gantry ring */}
        <group ref={outerRing} rotation={[Math.PI / 2.35, 0, 0]}>
          <mesh>
            <torusGeometry args={[2.35, 0.09, 16, 72]} />
            <meshStandardMaterial color="#181E2B" metalness={0.86} roughness={0.28} />
          </mesh>
          <mesh>
            <torusGeometry args={[2.46, 0.018, 8, 72]} />
            <meshStandardMaterial
              color="#FF6B1A"
              emissive="#FF6B1A"
              emissiveIntensity={1.5}
              toneMapped={false}
            />
          </mesh>
          {strutAngles.map((a, i) => (
            <group key={i} rotation={[0, 0, a]}>
              <mesh position={[2.0, 0, 0]}>
                <boxGeometry args={[0.7, 0.07, 0.14]} />
                <meshStandardMaterial color="#334155" metalness={0.8} roughness={0.3} />
              </mesh>
              <mesh position={[2.35, 0, 0.1]}>
                <cylinderGeometry args={[0.045, 0.045, 0.24, 10]} />
                <meshStandardMaterial color="#00D4FF" emissive="#00D4FF" emissiveIntensity={1.4} />
              </mesh>
            </group>
          ))}
        </group>

        {/* Lower octagonal docking pedestal */}
        <group position={[0, -1.9, 0]}>
          <mesh>
            <cylinderGeometry args={[2.1, 2.45, 0.18, 8]} />
            <meshStandardMaterial color="#111621" metalness={0.82} roughness={0.35} />
          </mesh>
          <mesh position={[0, 0.1, 0]}>
            <torusGeometry args={[2.12, 0.02, 8, 48]} />
            <meshStandardMaterial
              color="#00D4FF"
              emissive="#00D4FF"
              emissiveIntensity={1.2}
              transparent
              opacity={0.75}
            />
          </mesh>
        </group>

        <CargoNodes animate={animationsEnabled} />
        <OrbitalParticles count={particleCount} animate={animationsEnabled} />
      </group>
    </>
  );
};

export const HeroLogisticsCore: React.FC<{ scrollProgress?: number }> = ({
  scrollProgress = 0,
}) => {
  const { dpr, animationsEnabled, particleCount } = usePerformance();

  return (
    <WebGLGuard
      title="ScaleFlow 3D Orbital Core"
      subtitle="Interactive WebGL logistics hub (drag to rotate 360°)."
      fallbackMode="core"
    >
      {(active) => (
        <Canvas
          dpr={dpr}
          frameloop={active ? 'always' : 'demand'}
          camera={{ position: [0, 0.8, 7.2], fov: 42 }}
          gl={{ antialias: true, alpha: true, powerPreference: 'high-performance' }}
          className="cursor-grab active:cursor-grabbing"
        >
          <CoreRig
            scrollProgress={scrollProgress}
            animationsEnabled={animationsEnabled}
            particleCount={particleCount}
          />
          <OrbitControls
            enablePan={false}
            enableZoom={false}
            autoRotate={animationsEnabled}
            autoRotateSpeed={0.65}
            minPolarAngle={Math.PI * 0.2}
            maxPolarAngle={Math.PI * 0.8}
          />
        </Canvas>
      )}
    </WebGLGuard>
  );
};
