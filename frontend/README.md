# ScaleFlow 3D Frontend

Immersive 3D Enterprise Command Centre & Digital Twin built with React 18, TypeScript, Vite, Tailwind CSS, Three.js (`@react-three/fiber` / `@react-three/drei`), GSAP ScrollTrigger, Recharts, and Axios.

## Architecture

- `src/api/` — Typed Axios client (`http.ts`) with JWT Bearer injection, single-flight refresh rotation, correlation IDs (`X-Correlation-Id`), `429` rate-limit handling, and service bindings (`services.ts`, `types.ts`) matching all 7 backend microservices via API Gateway (`:8080`).
- `src/auth/` — `AuthContext`, `ProtectedRoute`, and RBAC permissions (`rbac.ts`) aligned with backend `@PreAuthorize` roles.
- `src/context/` — `PerformanceContext` (adaptive DPR, quality tiers `auto`/`high`/`balanced`/`low`, `prefers-reduced-motion`, WebGL probe) and `ToastContext`.
- `src/three/` — Lazy-loaded procedural Three.js scenes (`HeroLogisticsCore`, `GlobalSupplyGlobe`, `WarehouseDigitalTwin`, `ShipmentTracker3D`, `InventoryShowcase3D`, `AuthCube3D`) wrapped in `WebGLGuard` (visibility pause + context-loss & non-WebGL 2D SVG/CSS `Fallback2D`).
- `src/pages/` — 12 pages: Landing, Login, Register, Dashboard, Products & Inventory, Warehouses 3D, Orders, Payments, Suppliers, Purchase Orders, Shipments 3D, Notifications & Templates, Profile & Settings.

## Local Development

```powershell
# Ensure npm cache stays on D:
npm --cache D:\npm-cache install
npm run dev       # http://localhost:5173 (CORS pre-configured on API Gateway :8080)
npm test          # Vitest unit & component suite
npm run build     # TypeScript check + production Vite build
```
