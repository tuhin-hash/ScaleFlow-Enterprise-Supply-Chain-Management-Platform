import React from 'react';
import { Environment, Lightformer } from '@react-three/drei';
import { usePerformance } from '../context/PerformanceContext';

interface IndustrialStudioProps {
  keyPosition?: [number, number, number];
  keyIntensity?: number;
  ambientIntensity?: number;
  envIntensity?: number;
}

export const IndustrialStudio: React.FC<IndustrialStudioProps> = ({
  keyPosition = [7, 10, 8],
  keyIntensity = 1.9,
  ambientIntensity = 0.28,
  envIntensity = 0.65,
}) => {
  const { effectiveQuality } = usePerformance();
  const useShadows = effectiveQuality !== 'low';

  return (
    <>
      <ambientLight intensity={ambientIntensity} color="#d6e0ee" />
      <directionalLight
        position={keyPosition}
        intensity={keyIntensity}
        color="#f8fafc"
        castShadow={useShadows}
        shadow-mapSize-width={1024}
        shadow-mapSize-height={1024}
        shadow-bias={-0.0004}
      />
      {/* Cool steel rim light */}
      <directionalLight position={[-8, 5, -6]} intensity={0.75} color="#93c5fd" />
      {/* Subtle warm industrial bounce */}
      <pointLight position={[4, -1.5, 4]} intensity={0.45} color="#ff8547" distance={14} />

      {/* Local procedural studio reflections (zero external HDRI downloads) */}
      <Environment resolution={128} environmentIntensity={envIntensity}>
        <group rotation={[-Math.PI / 3, 0, 1]}>
          <Lightformer
            form="rect"
            intensity={2.2}
            position={[0, 5, -5]}
            scale={[10, 4, 1]}
            color="#f1f5f9"
          />
          <Lightformer
            form="rect"
            intensity={1.1}
            position={[-6, 2, 3]}
            scale={[6, 3, 1]}
            color="#bae6fd"
          />
          <Lightformer
            form="rect"
            intensity={0.9}
            position={[6, 1, 2]}
            scale={[5, 2, 1]}
            color="#fed7aa"
          />
        </group>
      </Environment>
    </>
  );
};
