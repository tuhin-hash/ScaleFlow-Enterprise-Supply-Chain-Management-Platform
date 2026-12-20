import * as THREE from 'three';

// Simplified equirectangular continent polygons [lng, lat] for crisp local cartography (zero external URLs)
const CONTINENT_POLYGONS: Array<Array<[number, number]>> = [
  // North America
  [[-168, 65], [-140, 70], [-95, 72], [-80, 62], [-60, 52], [-66, 44], [-75, 35], [-81, 25], [-90, 29], [-97, 26], [-96, 18], [-84, 10], [-78, 8], [-88, 14], [-105, 20], [-115, 32], [-124, 42], [-130, 55], [-152, 60], [-168, 65]],
  // Greenland
  [[-52, 60], [-42, 60], [-20, 72], [-22, 81], [-50, 82], [-68, 76], [-52, 60]],
  // South America
  [[-78, 9], [-71, 12], [-60, 8], [-48, 0], [-35, -6], [-39, -18], [-48, -28], [-58, -38], [-67, -54], [-74, -52], [-73, -36], [-71, -18], [-80, -5], [-78, 9]],
  // Europe
  [[-10, 36], [-9, 43], [-2, 43], [-4, 48], [2, 51], [8, 54], [10, 58], [5, 61], [16, 69], [28, 71], [42, 67], [56, 68], [56, 52], [44, 44], [30, 46], [24, 38], [16, 38], [12, 44], [5, 43], [-2, 36], [-10, 36]],
  // UK & Ireland
  [[-10, 52], [-6, 55], [-2, 58], [2, 53], [-5, 50], [-10, 52]],
  // Africa
  [[-17, 15], [-13, 28], [-6, 36], [10, 37], [25, 32], [33, 31], [43, 12], [51, 12], [42, 0], [40, -12], [35, -24], [27, -34], [18, -35], [14, -22], [12, -6], [9, 4], [-8, 5], [-17, 15]],
  // Madagascar
  [[44, -25], [49, -13], [50, -17], [47, -25], [44, -25]],
  // Asia
  [[28, 41], [42, 42], [54, 40], [56, 55], [68, 70], [105, 76], [140, 72], [176, 66], [162, 56], [142, 54], [132, 43], [122, 39], [121, 30], [114, 22], [108, 16], [103, 2], [98, 14], [91, 22], [80, 13], [77, 8], [72, 20], [66, 25], [56, 26], [49, 29], [43, 13], [35, 29], [28, 41]],
  // Japan
  [[130, 32], [136, 34], [141, 38], [145, 44], [140, 41], [135, 36], [130, 32]],
  // Indonesia / Borneo
  [[96, 5], [105, -6], [114, -8], [118, 1], [108, 2], [96, 5]],
  // Australia
  [[114, -22], [122, -17], [132, -12], [142, -11], [150, -22], [153, -29], [149, -38], [138, -36], [128, -32], [115, -34], [114, -22]],
  // New Zealand
  [[167, -46], [173, -41], [178, -37], [174, -43], [167, -46]],
];

let cachedWorldTex: THREE.CanvasTexture | null = null;

export function getWorldMapTexture(): THREE.CanvasTexture {
  if (cachedWorldTex) return cachedWorldTex;
  const w = 1024;
  const h = 512;
  const canvas = document.createElement('canvas');
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext('2d');

  if (ctx) {
    // Deep matte obsidian ocean
    ctx.fillStyle = '#0A0D12';
    ctx.fillRect(0, 0, w, h);

    // Subtle 15-degree cartographic graticule
    ctx.strokeStyle = 'rgba(138, 149, 165, 0.08)';
    ctx.lineWidth = 1;
    for (let lng = -180; lng <= 180; lng += 15) {
      const x = ((lng + 180) / 360) * w;
      ctx.beginPath();
      ctx.moveTo(x, 0);
      ctx.lineTo(x, h);
      ctx.stroke();
    }
    for (let lat = -75; lat <= 75; lat += 15) {
      const y = ((90 - lat) / 180) * h;
      ctx.beginPath();
      ctx.moveTo(0, y);
      ctx.lineTo(w, y);
      ctx.stroke();
    }

    // Continents in machined graphite-slate with crisp edge
    ctx.fillStyle = '#232B38';
    ctx.strokeStyle = '#3C495C';
    ctx.lineWidth = 1.5;

    for (const poly of CONTINENT_POLYGONS) {
      ctx.beginPath();
      poly.forEach(([lng, lat], idx) => {
        const x = ((lng + 180) / 360) * w;
        const y = ((90 - lat) / 180) * h;
        if (idx === 0) ctx.moveTo(x, y);
        else ctx.lineTo(x, y);
      });
      ctx.closePath();
      ctx.fill();
      ctx.stroke();
    }
  }

  const tex = new THREE.CanvasTexture(canvas);
  tex.colorSpace = THREE.SRGBColorSpace;
  tex.anisotropy = 4;
  cachedWorldTex = tex;
  return tex;
}
