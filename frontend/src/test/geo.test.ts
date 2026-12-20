import { describe, expect, it } from 'vitest';
import { buildArcCurve, latLngToVec3, resolveGeoCoords } from '../three/geo';

describe('3D Globe geo utilities', () => {
  it('resolves known cities and countries deterministically', () => {
    const pune = resolveGeoCoords('Pune', 'India');
    expect(pune.lat).toBeCloseTo(18.5204, 2);
    expect(pune.lng).toBeCloseTo(73.8567, 2);
    expect(pune.approximate).toBe(true);
  });

  it('converts lat/lng to sphere coordinates at exact radius', () => {
    const v = latLngToVec3(0, 0, 2);
    expect(v.length()).toBeCloseTo(2, 4);
  });

  it('creates an elevated arc midpoint above the globe surface', () => {
    const a = latLngToVec3(18.52, 73.85, 2);
    const b = latLngToVec3(51.5, -0.12, 2);
    const curve = buildArcCurve(a, b, 2);
    expect(curve.getPoint(0.5).length()).toBeGreaterThan(2);
  });
});
