# ScaleFlow — 3D Visual Redesign Plan (Premium Industrial Digital Twin)

## 1. Existing 3D Component Inventory & Audit

| Component | Current Implementation | Visual & UX Problems Identified |
| :--- | :--- | :--- |
| `HeroLogisticsCore.tsx` | Floating wireframe icosahedron + emissive orange sphere + 2 tilted neon torus rings + floating octahedron dust | Looks like a generic sci-fi orb rather than an enterprise logistics centerpiece; lacks grounded industrial proportions, shadows, and Reset View control; `OrbitControls` `autoRotate` fights manual drag. |
| `GlobalSupplyGlobe.tsx` | Plain dark sphere + `wireframe` mesh overlay + bright neon torus rings | No continent/ocean differentiation; bright neon rings distract from shipping arcs; lacks studio reflections and Reset View control. |
| `WarehouseDigitalTwin.tsx` | Simple dark boxes on basic 4-post frames + cyan glowing conveyor strips + blue top cap | Looks toy-like; lacks structural steel columns, roof trusses, authentic orange-beam/galvanized-upright pallet racking, EUR pallets, carton stacks, floor safety markings, and shadows. |
| `ShipmentTracker3D.tsx` | Blocky 4-box truck silhouette + glowing cyan/orange slabs on a thin dark bar | Truck proportions are crude; corridor lacks lane markings, guardrails, and realistic milestone gantries; lacks Reset View. |
| `InventoryShowcase3D.tsx` | Glowing green/cyan cylinder inside a transparent cylinder | Looks like a sci-fi potion/battery tube rather than physical palletized inventory; lacks realistic cargo cartons and utilization plinth. |
| `AuthCube3D.tsx` | Wireframe octahedron + dodecahedron + 2 neon torus rings | Generic geometric shapes; does not match an industrial security vault aesthetic. |
| `WebGLGuard.tsx` / `Fallback2D.tsx` | ErrorBoundary + `IntersectionObserver` + `visibilitychange` + 2D fallback | Solid foundation — keep and enhance with shared studio/controls configuration. |

## 2. Shared 3D Visual Design System

- **`src/three/designSystem.ts`**:
  - **Color & Material Palette**: Deep graphite (`#090B0E`–`#12161E`), brushed steel (`#8B95A5`, `metalness: 0.85, roughness: 0.28`), anodized charcoal (`#1C222C`, `metalness: 0.72, roughness: 0.36`), galvanized steel (`#647080`), authentic rack safety orange (`#D95414`), corrugated container slate (`#252D3A`), matte concrete (`#14181F`, `roughness: 0.9`), cardboard carton (`#9C7A54`, `roughness: 0.85`), restrained LED emissives.
  - **Shared Material & Geometry Disposal**: Cached/shared `THREE.MeshStandardMaterial` instances and procedural canvas textures (corrugated steel bump/roughness, world continent map, concrete/asphalt surface).
- **`src/three/IndustrialStudio.tsx`**:
  - Procedural `<Environment resolution={128}>` using `<Lightformer>` panels (zero external HDRI downloads!) for realistic metallic reflections.
  - Balanced key/fill/rim directional lights with soft shadow map on `high`/`balanced` tiers, disabled cleanly on `low` tier.
- **`src/three/OrbitRig.tsx`**:
  - Standardized `OrbitControls` with smooth damping (`0.06`), touch support, sensible zoom/polar bounds, pause idle drift during user interaction, double-click reset, and a crisp overlay **Reset View** button.

## 3. Replacement Designs

1. **Hero Logistics Core**: 20ft ISO intermodal shipping container (corrugated steel walls, corner castings, double cargo doors with locking bars) mounted inside an articulated steel gantry crane cradle on a chamfered industrial turntable plinth with grounded contact shadow.
2. **Global Supply Globe**: Procedural equirectangular canvas-textured globe (matte charcoal continents vs deep obsidian oceans, subtle 15° graticule), restrained metallic gimbal ring, smooth quadratic Bezier shipping routes, and machined hex-pedestal markers (clickable, preserving all `GlobeNode` data).
3. **Warehouse Digital Twin**: Realistic distribution center bay with sealed concrete floor, safety aisle markings, structural steel I-beam columns, overhead trusses, authentic orange-beam/galvanized-upright selective pallet racking, EUR pallets with proportional carton stacks, and an industrial roller conveyor. Preserves all `TwinSlot` click & stock-adjustment behavior.
4. **Shipment Tracker 3D**: Detailed 3-axle articulated semi-truck + 40ft corrugated freight container on a marked asphalt logistics corridor with steel guardrails and milestone gantries synced to `ShipmentStatus`.
5. **Inventory Showcase 3D**: Steel-framed palletized inspection bay on a brushed-steel plinth displaying physical stacked cartons (`availableQty`) and strapped reserved crates (`reservedQty`) with a restrained status indicator bar.
6. **Auth Identity Object**: Lightweight machined brushed-steel cryptographic monolith with recessed orange status slit.

## 4. Implementation Sequence & Performance

1. Build `designSystem.ts`, `worldMapTexture.ts`, `IndustrialStudio.tsx`, and `OrbitRig.tsx`.
2. Redesign `HeroLogisticsCore.tsx`, `GlobalSupplyGlobe.tsx`, and `AuthCube3D.tsx`.
3. Redesign `WarehouseDigitalTwin.tsx`, `ShipmentTracker3D.tsx`, and `InventoryShowcase3D.tsx`.
4. Verify `tsc --noEmit`, `vitest run`, `vite build`, and live browser WebGL rendering at `1440x900` and `390x844`.
5. Maintain adaptive DPR, `frameloop="demand"` when offscreen/hidden, `prefers-reduced-motion` support, and `Fallback2D`.
