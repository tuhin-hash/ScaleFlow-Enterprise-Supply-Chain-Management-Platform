import * as THREE from 'three';

const CITY_COORDS: Record<string, [number, number]> = {
  // India
  mumbai: [19.076, 72.8777],
  pune: [18.5204, 73.8567],
  delhi: [28.6139, 77.209],
  'new delhi': [28.6139, 77.209],
  bengaluru: [12.9716, 77.5946],
  bangalore: [12.9716, 77.5946],
  hyderabad: [17.385, 78.4867],
  chennai: [13.0827, 80.2707],
  kolkata: [22.5726, 88.3639],
  ahmedabad: [23.0225, 72.5714],
  // Americas
  austin: [30.2672, -97.7431],
  dallas: [32.7767, -96.797],
  'new york': [40.7128, -74.006],
  chicago: [41.8781, -87.6298],
  seattle: [47.6062, -122.3321],
  'san francisco': [37.7749, -122.4194],
  'los angeles': [34.0522, -118.2437],
  houston: [29.7604, -95.3698],
  toronto: [43.6532, -79.3832],
  'sao paulo': [-23.5505, -46.6333],
  mexico: [19.4326, -99.1332],
  // Europe
  london: [51.5074, -0.1278],
  rotterdam: [51.9244, 4.4777],
  amsterdam: [52.3676, 4.9041],
  hamburg: [53.5511, 9.9937],
  berlin: [52.52, 13.405],
  munich: [48.1351, 11.582],
  frankfurt: [50.1109, 8.6821],
  paris: [48.8566, 2.3522],
  madrid: [40.4168, -3.7038],
  milan: [45.4642, 9.19],
  // Asia-Pacific & Middle East
  singapore: [1.3521, 103.8198],
  dubai: [25.2048, 55.2708],
  tokyo: [35.6762, 139.6503],
  osaka: [34.6937, 135.5023],
  seoul: [37.5665, 126.978],
  shanghai: [31.2304, 121.4737],
  shenzhen: [22.5431, 114.0579],
  'hong kong': [22.3193, 114.1694],
  sydney: [-33.8688, 151.2093],
  melbourne: [-37.8136, 144.9631],
  bangkok: [13.7563, 100.5018],
  jakarta: [-6.2088, 106.8456],
};

const COUNTRY_COORDS: Record<string, [number, number]> = {
  india: [20.5937, 78.9629],
  usa: [37.0902, -95.7129],
  'united states': [37.0902, -95.7129],
  uk: [55.3781, -3.436],
  germany: [51.1657, 10.4515],
  netherlands: [52.1326, 5.2913],
  france: [46.2276, 2.2137],
  china: [35.8617, 104.1954],
  japan: [36.2048, 138.2529],
  singapore: [1.3521, 103.8198],
  uae: [23.4241, 53.8478],
  australia: [-25.2744, 133.7751],
  canada: [56.1304, -106.3468],
  brazil: [-14.235, -51.9253],
};

export function hashToLatLng(seed: string): [number, number] {
  let hash = 0;
  for (let i = 0; i < seed.length; i++) {
    hash = (hash * 31 + seed.charCodeAt(i)) | 0;
  }
  const lat = ((Math.abs(hash) % 90) - 45) * 0.9;
  const lng = ((Math.abs(hash >> 3) % 320) - 160);
  return [lat, lng];
}

export function resolveGeoCoords(
  locationText?: string | null,
  countryText?: string | null,
  fallbackSeed = 'hub'
): { lat: number; lng: number; approximate: boolean } {
  const hay = `${locationText ?? ''} ${countryText ?? ''}`.toLowerCase();
  for (const [city, coords] of Object.entries(CITY_COORDS)) {
    if (hay.includes(city)) return { lat: coords[0], lng: coords[1], approximate: true };
  }
  for (const [country, coords] of Object.entries(COUNTRY_COORDS)) {
    if (hay.includes(country)) return { lat: coords[0], lng: coords[1], approximate: true };
  }
  const [lat, lng] = hashToLatLng(fallbackSeed);
  return { lat, lng, approximate: true };
}

export function latLngToVec3(lat: number, lng: number, radius: number): THREE.Vector3 {
  const phi = (90 - lat) * (Math.PI / 180);
  const theta = (lng + 180) * (Math.PI / 180);
  const x = -radius * Math.sin(phi) * Math.cos(theta);
  const z = radius * Math.sin(phi) * Math.sin(theta);
  const y = radius * Math.cos(phi);
  return new THREE.Vector3(x, y, z);
}

export function buildArcCurve(
  start: THREE.Vector3,
  end: THREE.Vector3,
  radius: number
): THREE.QuadraticBezierCurve3 {
  const mid = start.clone().add(end).multiplyScalar(0.5);
  const dist = start.distanceTo(end);
  const altitude = radius + Math.min(dist * 0.34, radius * 0.55);
  mid.normalize().multiplyScalar(altitude);
  return new THREE.QuadraticBezierCurve3(start, mid, end);
}

export interface GlobeNode {
  id: string;
  label: string;
  subtitle: string;
  kind: 'warehouse' | 'supplier';
  lat: number;
  lng: number;
  status?: string;
  meta?: Record<string, string>;
}

export const REFERENCE_PREVIEW_NODES: GlobeNode[] = [
  { id: 'ref-pune', label: 'Pune Hub (Preview)', subtitle: 'Sample regional node', kind: 'warehouse', lat: 18.52, lng: 73.85, status: 'ACTIVE' },
  { id: 'ref-rot', label: 'Rotterdam Port (Preview)', subtitle: 'Sample European hub', kind: 'warehouse', lat: 51.92, lng: 4.47, status: 'ACTIVE' },
  { id: 'ref-aus', label: 'Austin DC (Preview)', subtitle: 'Sample Americas hub', kind: 'warehouse', lat: 30.26, lng: -97.74, status: 'ACTIVE' },
  { id: 'ref-sgp', label: 'Singapore Hub (Preview)', subtitle: 'Sample APAC node', kind: 'supplier', lat: 1.35, lng: 103.82, status: 'ACTIVE' },
  { id: 'ref-tok', label: 'Tokyo Mfg (Preview)', subtitle: 'Sample supplier', kind: 'supplier', lat: 35.67, lng: 139.65, status: 'ACTIVE' },
  { id: 'ref-lon', label: 'London Depot (Preview)', subtitle: 'Sample supplier', kind: 'supplier', lat: 51.5, lng: -0.12, status: 'ACTIVE' },
  { id: 'ref-dub', label: 'Dubai Transit (Preview)', subtitle: 'Sample supplier', kind: 'supplier', lat: 25.2, lng: 55.27, status: 'ACTIVE' },
];
