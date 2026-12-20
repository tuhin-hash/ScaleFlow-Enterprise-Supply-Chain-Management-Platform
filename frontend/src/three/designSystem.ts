import * as THREE from 'three';

export const INDUSTRIAL_COLORS = {
  obsidianBg: '#080A0E',
  graphiteBg: '#0E1218',
  charcoalMetal: '#1B212B',
  anodizedDark: '#12161D',
  brushedSteel: '#8A95A5',
  galvanizedSteel: '#636E7E',
  containerSlate: '#252E3C',
  rackBeamOrange: '#D95414',
  industrialOrange: '#FF6B1A',
  steelBlue: '#3B82F6',
  healthyEmerald: '#10B981',
  criticalRed: '#DC2626',
  cardboard: '#9B7A54',
  palletWood: '#7A5C3E',
  concreteFloor: '#14181F',
  asphaltRoad: '#12151B',
  rubberTire: '#0D1014',
} as const;

let cachedCorrugatedBump: THREE.CanvasTexture | null = null;
let cachedConcreteMap: THREE.CanvasTexture | null = null;

export function getCorrugatedBumpTexture(): THREE.CanvasTexture {
  if (cachedCorrugatedBump) return cachedCorrugatedBump;
  const canvas = document.createElement('canvas');
  canvas.width = 256;
  canvas.height = 64;
  const ctx = canvas.getContext('2d');
  if (ctx) {
    const grad = ctx.createLinearGradient(0, 0, 256, 0);
    for (let i = 0; i <= 16; i++) {
      const stop = i / 16;
      const shade = i % 2 === 0 ? '#ffffff' : '#303030';
      grad.addColorStop(stop, shade);
    }
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, 256, 64);
  }
  const tex = new THREE.CanvasTexture(canvas);
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  tex.repeat.set(3, 1);
  cachedCorrugatedBump = tex;
  return tex;
}

export function getConcreteFloorTexture(): THREE.CanvasTexture {
  if (cachedConcreteMap) return cachedConcreteMap;
  const canvas = document.createElement('canvas');
  canvas.width = 256;
  canvas.height = 256;
  const ctx = canvas.getContext('2d');
  if (ctx) {
    ctx.fillStyle = '#151921';
    ctx.fillRect(0, 0, 256, 256);
    // Subtle slab expansion joints + micro speckle
    ctx.strokeStyle = 'rgba(255,255,255,0.035)';
    ctx.lineWidth = 1;
    ctx.strokeRect(0, 0, 128, 128);
    ctx.strokeRect(128, 128, 128, 128);
    for (let i = 0; i < 650; i++) {
      const x = (i * 73) % 256;
      const y = (i * 137) % 256;
      ctx.fillStyle = i % 2 === 0 ? 'rgba(255,255,255,0.025)' : 'rgba(0,0,0,0.14)';
      ctx.fillRect(x, y, 2, 2);
    }
  }
  const tex = new THREE.CanvasTexture(canvas);
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  tex.repeat.set(8, 8);
  cachedConcreteMap = tex;
  return tex;
}

export const PBR_PRESETS = {
  brushedSteel: { color: INDUSTRIAL_COLORS.brushedSteel, metalness: 0.86, roughness: 0.28 },
  galvanizedSteel: { color: INDUSTRIAL_COLORS.galvanizedSteel, metalness: 0.8, roughness: 0.36 },
  anodizedGraphite: { color: INDUSTRIAL_COLORS.anodizedDark, metalness: 0.72, roughness: 0.38 },
  charcoalSteel: { color: INDUSTRIAL_COLORS.charcoalMetal, metalness: 0.78, roughness: 0.34 },
  containerSlate: { color: INDUSTRIAL_COLORS.containerSlate, metalness: 0.65, roughness: 0.42 },
  rackOrange: { color: INDUSTRIAL_COLORS.rackBeamOrange, metalness: 0.42, roughness: 0.46 },
  cardboard: { color: INDUSTRIAL_COLORS.cardboard, metalness: 0.05, roughness: 0.86 },
  palletWood: { color: INDUSTRIAL_COLORS.palletWood, metalness: 0.04, roughness: 0.88 },
  rubberTire: { color: INDUSTRIAL_COLORS.rubberTire, metalness: 0.08, roughness: 0.85 },
} as const;
