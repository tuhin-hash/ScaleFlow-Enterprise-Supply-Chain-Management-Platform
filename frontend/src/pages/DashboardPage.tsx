import React, { Suspense, lazy, useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Activity,
  AlertTriangle,
  ArrowUpRight,
  Bell,
  Boxes,
  DollarSign,
  Factory,
  PackageCheck,
  RefreshCw,
  Truck,
  Warehouse as WarehouseIcon,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { useAuth } from '../auth/AuthContext';
import { hasRole, PERMISSIONS } from '../auth/rbac';
import {
  inventoryApi,
  notificationApi,
  orderApi,
  paymentApi,
  productApi,
  shipmentApi,
  supplierApi,
  warehouseApi,
} from '../api/services';
import type {
  NotificationItem,
  Order,
  Payment,
  Product,
  ProductInventorySummary,
  Shipment,
  Supplier,
  Warehouse,
} from '../api/types';
import { AnimatedCounter } from '../components/AnimatedCounter';
import { PageTransition } from '../components/PageTransition';
import { LoadingState, PageHeader } from '../components/StateViews';
import { StatusBadge } from '../components/StatusBadge';
import { GlobeNode, resolveGeoCoords } from '../three/geo';
import { formatCurrency, formatDateTime } from '../utils/format';

const GlobalSupplyGlobe = lazy(() =>
  import('../three/GlobalSupplyGlobe').then((m) => ({ default: m.GlobalSupplyGlobe }))
);

const CHART_COLORS = ['#FF6B1A', '#00D4FF', '#10B981', '#3B82F6', '#F59E0B', '#EF4444', '#A855F7'];

export const DashboardPage: React.FC = () => {
  const { user, unreadCount } = useAuth();
  const [loading, setLoading] = useState(true);
  const [products, setProducts] = useState<Product[]>([]);
  const [productTotal, setProductTotal] = useState(0);
  const [warehouses, setWarehouses] = useState<Warehouse[]>([]);
  const [invMap, setInvMap] = useState<Record<string, ProductInventorySummary>>({});
  const [orders, setOrders] = useState<Order[]>([]);
  const [orderTotal, setOrderTotal] = useState(0);
  const [payments, setPayments] = useState<Payment[]>([]);
  const [suppliers, setSuppliers] = useState<Supplier[]>([]);
  const [shipments, setShipments] = useState<Shipment[]>([]);
  const [notifications, setNotifications] = useState<NotificationItem[]>([]);
  const [selectedNode, setSelectedNode] = useState<GlobeNode | null>(null);

  const canOrders = hasRole(user?.role, PERMISSIONS.accessOrders);
  const canSuppliers = hasRole(user?.role, PERMISSIONS.viewSuppliers);
  const canShipments = hasRole(user?.role, PERMISSIONS.viewShipments);

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [prodRes, whRes, notifRes] = await Promise.allSettled([
        productApi.search({ page: 0, size: 12 }),
        warehouseApi.list(),
        notificationApi.list({ page: 0, size: 6 }),
      ]);

      const fetchedProds = prodRes.status === 'fulfilled' ? prodRes.value.items : [];
      if (prodRes.status === 'fulfilled') {
        setProducts(fetchedProds);
        setProductTotal(prodRes.value.totalElements);
      }
      if (whRes.status === 'fulfilled') setWarehouses(whRes.value);
      if (notifRes.status === 'fulfilled') setNotifications(notifRes.value.items);

      // Fetch real inventory summaries for top products (bounded)
      if (fetchedProds.length > 0) {
        const summaries = await Promise.allSettled(
          fetchedProds.slice(0, 10).map((p) => inventoryApi.getSummary(p.id))
        );
        const nextMap: Record<string, ProductInventorySummary> = {};
        summaries.forEach((s) => {
          if (s.status === 'fulfilled') nextMap[s.value.productId] = s.value;
        });
        setInvMap(nextMap);
      }

      if (canOrders) {
        const ordRes = await orderApi.list({ page: 0, size: 25 }).catch(() => null);
        if (ordRes) {
          setOrders(ordRes.items);
          setOrderTotal(ordRes.totalElements);
          const paySettled = await Promise.allSettled(
            ordRes.items.slice(0, 12).map((o) => paymentApi.getByOrderId(o.id))
          );
          setPayments(
            paySettled
              .filter((r): r is PromiseFulfilledResult<Payment> => r.status === 'fulfilled')
              .map((r) => r.value)
          );
        }
      }

      if (canSuppliers) {
        const supRes = await supplierApi.list({ page: 0, size: 20 }).catch(() => null);
        if (supRes) setSuppliers(supRes.items);
      }

      if (canShipments) {
        const shipRes = await shipmentApi.list({ page: 0, size: 25 }).catch(() => null);
        if (shipRes) setShipments(shipRes.items);
      }
    } finally {
      setLoading(false);
    }
  }, [canOrders, canSuppliers, canShipments]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  const confirmedRevenue = useMemo(
    () =>
      orders
        .filter((o) => o.status === 'CONFIRMED')
        .reduce((acc, o) => acc + Number(o.totalAmount || 0), 0),
    [orders]
  );

  const lowStockCount = useMemo(() => {
    let count = 0;
    Object.values(invMap).forEach((s) => {
      if (s.warehouses.some((w) => w.availableQty <= w.reorderThreshold)) count += 1;
    });
    return count;
  }, [invMap]);

  const globeNodes = useMemo<GlobeNode[]>(() => {
    const whNodes: GlobeNode[] = warehouses.map((w) => {
      const coords = resolveGeoCoords(w.location, undefined, w.code);
      return {
        id: `wh-${w.id}`,
        label: w.name,
        subtitle: `${w.code} · ${w.location}`,
        kind: 'warehouse',
        lat: coords.lat,
        lng: coords.lng,
        status: w.active ? 'ACTIVE' : 'INACTIVE',
      };
    });
    const supNodes: GlobeNode[] = suppliers.map((s) => {
      const coords = resolveGeoCoords(s.city, s.country, s.supplierCode);
      return {
        id: `sup-${s.id}`,
        label: s.companyName,
        subtitle: `${s.city}, ${s.country}`,
        kind: 'supplier',
        lat: coords.lat,
        lng: coords.lng,
        status: s.status,
      };
    });
    return [...whNodes, ...supNodes];
  }, [warehouses, suppliers]);

  const orderStatusData = useMemo(() => {
    const counts: Record<string, number> = {};
    orders.forEach((o) => {
      counts[o.status] = (counts[o.status] ?? 0) + 1;
    });
    return Object.entries(counts).map(([name, value]) => ({ name, value }));
  }, [orders]);

  const paymentStatusData = useMemo(() => {
    const counts: Record<string, number> = {};
    payments.forEach((p) => {
      counts[p.status] = (counts[p.status] ?? 0) + 1;
    });
    return Object.entries(counts).map(([name, value]) => ({ name, value }));
  }, [payments]);

  const shipmentStatusData = useMemo(() => {
    const counts: Record<string, number> = {};
    shipments.forEach((s) => {
      counts[s.status] = (counts[s.status] ?? 0) + 1;
    });
    return Object.entries(counts).map(([name, value]) => ({ name: name.replace(/_/g, ' '), value }));
  }, [shipments]);

  const inventoryChartData = useMemo(
    () =>
      products.slice(0, 8).map((p) => {
        const s = invMap[p.id];
        return {
          name: p.sku.slice(0, 10),
          available: s?.totalAvailable ?? 0,
          reserved: s?.totalReserved ?? 0,
        };
      }),
    [products, invMap]
  );

  const supplierStatusData = useMemo(() => {
    const counts: Record<string, number> = {};
    suppliers.forEach((s) => {
      counts[s.status] = (counts[s.status] ?? 0) + 1;
    });
    return Object.entries(counts).map(([name, value]) => ({ name, value }));
  }, [suppliers]);

  return (
    <PageTransition>
      <PageHeader
        eyebrow="Live Analytics Command Centre"
        title={`Welcome, ${user?.fullName?.split(' ')[0] ?? 'Operator'}`}
        subtitle="Real-time operational telemetry fetched directly through ScaleFlow API Gateway."
        actions={
          <button onClick={loadData} disabled={loading} className="btn-secondary text-xs">
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh Live Data
          </button>
        }
      />

      {/* KPI Strip */}
      <div className="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
        <KpiCard
          label="Products"
          value={productTotal}
          icon={Boxes}
          accent="text-sf-cyan"
          to="/inventory"
        />
        <KpiCard
          label="Low Stock SKUs"
          value={lowStockCount}
          icon={AlertTriangle}
          accent={lowStockCount > 0 ? 'text-sf-orange' : 'text-emerald-400'}
          to="/inventory"
        />
        <KpiCard
          label="Warehouses"
          value={warehouses.length}
          icon={WarehouseIcon}
          accent="text-blue-400"
          to="/warehouses"
        />
        <KpiCard
          label="Orders"
          value={canOrders ? orderTotal : 0}
          icon={PackageCheck}
          accent="text-emerald-400"
          note={canOrders ? undefined : 'Role-restricted'}
          to="/orders"
        />
        <KpiCard
          label="Confirmed Revenue"
          value={confirmedRevenue}
          prefix="$"
          decimals={2}
          icon={DollarSign}
          accent="text-sf-orange"
          note={canOrders ? 'Sampled page' : 'Role-restricted'}
          to="/payments"
        />
        <KpiCard
          label="Unread Alerts"
          value={unreadCount}
          icon={Bell}
          accent="text-amber-400"
          to="/notifications"
        />
      </div>

      {/* Main 3D Globe + Order Status */}
      <div className="mb-6 grid grid-cols-1 gap-5 lg:grid-cols-12">
        <div className="glass-panel p-5 lg:col-span-8">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="font-display text-lg font-semibold text-white">
                Global Supply Chain Digital Twin
              </h2>
              <p className="text-xs text-slate-400">
                {globeNodes.length > 0
                  ? `${warehouses.length} warehouses & ${suppliers.length} suppliers (city-level approximate coordinates)`
                  : 'Create warehouses or suppliers to populate live globe nodes.'}
              </p>
            </div>
            <div className="flex items-center gap-3 text-[11px] text-slate-400">
              <span className="inline-flex items-center gap-1.5">
                <span className="h-2 w-2 rounded-full bg-sf-orange" /> Warehouses
              </span>
              <span className="inline-flex items-center gap-1.5">
                <span className="h-2 w-2 rounded-full bg-sf-cyan" /> Suppliers
              </span>
            </div>
          </div>
          <Suspense fallback={<LoadingState label="Initializing 3D Globe…" className="h-[360px]" />}>
            <GlobalSupplyGlobe
              nodes={globeNodes}
              selectedId={selectedNode?.id}
              onSelectNode={setSelectedNode}
              heightClass="h-[360px]"
            />
          </Suspense>
          {selectedNode && (
            <div className="mt-3 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-sf-cyan/25 bg-sf-graphite/80 px-4 py-2.5 text-xs">
              <div>
                <p className="font-semibold text-white">{selectedNode.label}</p>
                <p className="text-slate-400">{selectedNode.subtitle}</p>
              </div>
              <div className="flex items-center gap-2">
                {selectedNode.status && <StatusBadge status={selectedNode.status} />}
                <button
                  onClick={() => setSelectedNode(null)}
                  className="btn-ghost px-2 py-1 text-[11px]"
                >
                  Clear
                </button>
              </div>
            </div>
          )}
        </div>

        <div className="glass-panel flex flex-col p-5 lg:col-span-4">
          <div className="mb-3 flex items-center justify-between">
            <h2 className="font-display text-lg font-semibold text-white">Order Lifecycle Mix</h2>
            <Link to="/orders" className="text-xs text-sf-cyan hover:underline">
              View all
            </Link>
          </div>
          {orderStatusData.length === 0 ? (
            <p className="my-auto py-12 text-center text-xs text-slate-400">
              {canOrders ? 'No orders yet.' : 'Order analytics visible to ADMIN / CUSTOMER roles.'}
            </p>
          ) : (
            <div className="h-[260px] w-full">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie
                    data={orderStatusData}
                    dataKey="value"
                    nameKey="name"
                    cx="50%"
                    cy="50%"
                    innerRadius={56}
                    outerRadius={86}
                    paddingAngle={4}
                  >
                    {orderStatusData.map((_, idx) => (
                      <Cell key={idx} fill={CHART_COLORS[idx % CHART_COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip
                    contentStyle={{
                      background: '#0C0F15',
                      border: '1px solid rgba(148,163,184,0.2)',
                      borderRadius: 8,
                      fontSize: 12,
                    }}
                  />
                </PieChart>
              </ResponsiveContainer>
            </div>
          )}
          <div className="mt-2 flex flex-wrap gap-2">
            {orderStatusData.map((d, idx) => (
              <span
                key={d.name}
                className="inline-flex items-center gap-1.5 rounded-full border border-slate-400/15 bg-slate-900/60 px-2.5 py-0.5 text-[11px] text-slate-300"
              >
                <span
                  className="h-2 w-2 rounded-full"
                  style={{ background: CHART_COLORS[idx % CHART_COLORS.length] }}
                />
                {d.name}: {d.value}
              </span>
            ))}
          </div>
        </div>
      </div>

      {/* Analytics Row: Inventory Distribution + Shipment Pipeline */}
      <div className="mb-6 grid grid-cols-1 gap-5 lg:grid-cols-2">
        <div className="glass-panel p-5">
          <div className="mb-4 flex items-center justify-between">
            <h2 className="font-display text-base font-semibold text-white">
              Inventory Available vs Reserved
            </h2>
            <Link to="/inventory" className="text-xs text-sf-cyan hover:underline">
              Manage stock
            </Link>
          </div>
          {inventoryChartData.length === 0 ? (
            <p className="py-16 text-center text-xs text-slate-400">No inventory data available.</p>
          ) : (
            <div className="h-[240px]">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={inventoryChartData}>
                  <CartesianGrid stroke="rgba(148,163,184,0.1)" vertical={false} />
                  <XAxis dataKey="name" stroke="#94a3b8" fontSize={11} />
                  <YAxis stroke="#94a3b8" fontSize={11} />
                  <Tooltip
                    contentStyle={{
                      background: '#0C0F15',
                      border: '1px solid rgba(148,163,184,0.2)',
                      borderRadius: 8,
                      fontSize: 12,
                    }}
                  />
                  <Bar dataKey="available" name="Available" fill="#10B981" radius={[4, 4, 0, 0]} />
                  <Bar dataKey="reserved" name="Reserved" fill="#00D4FF" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>

        <div className="glass-panel p-5">
          <div className="mb-4 flex items-center justify-between">
            <h2 className="font-display text-base font-semibold text-white">
              Shipment Pipeline Status
            </h2>
            <Link to="/shipments" className="text-xs text-sf-cyan hover:underline">
              Track 3D
            </Link>
          </div>
          {shipmentStatusData.length === 0 ? (
            <p className="py-16 text-center text-xs text-slate-400">
              {canShipments ? 'No shipments recorded yet.' : 'Role-restricted view.'}
            </p>
          ) : (
            <div className="h-[240px]">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={shipmentStatusData}>
                  <CartesianGrid stroke="rgba(148,163,184,0.1)" vertical={false} />
                  <XAxis dataKey="name" stroke="#94a3b8" fontSize={10} />
                  <YAxis stroke="#94a3b8" fontSize={11} allowDecimals={false} />
                  <Tooltip
                    contentStyle={{
                      background: '#0C0F15',
                      border: '1px solid rgba(148,163,184,0.2)',
                      borderRadius: 8,
                      fontSize: 12,
                    }}
                  />
                  <Bar dataKey="value" name="Shipments" fill="#FF6B1A" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>
      </div>

      {/* Bottom Row: Payment Stats + Supplier Performance + Live Feed */}
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-3">
        <div className="glass-panel p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="flex items-center gap-2 font-display text-base font-semibold text-white">
              <Activity className="h-4 w-4 text-sf-cyan" /> Payment Simulation Stats
            </h3>
          </div>
          {paymentStatusData.length === 0 ? (
            <p className="py-8 text-center text-xs text-slate-400">No sampled payments found.</p>
          ) : (
            <div className="space-y-2.5">
              {paymentStatusData.map((p) => (
                <div
                  key={p.name}
                  className="flex items-center justify-between rounded-lg border border-slate-400/10 bg-sf-graphite/70 px-3 py-2 text-xs"
                >
                  <StatusBadge status={p.name} />
                  <span className="font-mono font-semibold text-white tabular-nums">{p.value}</span>
                </div>
              ))}
              <p className="pt-1 text-[10px] text-slate-500">
                Simulated payments only — fetched from recent orders ({payments.length} matched).
              </p>
            </div>
          )}
        </div>

        <div className="glass-panel p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="flex items-center gap-2 font-display text-base font-semibold text-white">
              <Factory className="h-4 w-4 text-sf-orange" /> Supplier Network Health
            </h3>
          </div>
          {supplierStatusData.length === 0 ? (
            <p className="py-8 text-center text-xs text-slate-400">
              {canSuppliers ? 'No suppliers registered.' : 'Visible to procurement/admin roles.'}
            </p>
          ) : (
            <div className="space-y-2.5">
              {supplierStatusData.map((s) => (
                <div
                  key={s.name}
                  className="flex items-center justify-between rounded-lg border border-slate-400/10 bg-sf-graphite/70 px-3 py-2 text-xs"
                >
                  <StatusBadge status={s.name} />
                  <span className="font-mono font-semibold text-white tabular-nums">{s.value}</span>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="glass-panel p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="flex items-center gap-2 font-display text-base font-semibold text-white">
              <Truck className="h-4 w-4 text-emerald-400" /> Recent Alerts
            </h3>
            <Link to="/notifications" className="text-xs text-sf-cyan hover:underline">
              Inbox
            </Link>
          </div>
          {notifications.length === 0 ? (
            <p className="py-8 text-center text-xs text-slate-400">No recent notifications.</p>
          ) : (
            <div className="space-y-2">
              {notifications.slice(0, 4).map((n) => (
                <div
                  key={n.id}
                  className="rounded-lg border border-slate-400/10 bg-sf-graphite/70 px-3 py-2"
                >
                  <div className="flex items-center justify-between gap-2">
                    <p className="truncate text-xs font-semibold text-slate-200">{n.title}</p>
                    <StatusBadge status={n.status} className="scale-90" />
                  </div>
                  <p className="mt-0.5 text-[10px] text-slate-400">{formatDateTime(n.createdAt)}</p>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Recent Orders quick table */}
      {orders.length > 0 && (
        <div className="glass-panel mt-6 p-5">
          <div className="mb-3 flex items-center justify-between">
            <h3 className="font-display text-base font-semibold text-white">Latest Orders</h3>
            <Link to="/orders" className="inline-flex items-center gap-1 text-xs text-sf-cyan hover:underline">
              Open Orders <ArrowUpRight className="h-3 w-3" />
            </Link>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-400/10 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                <tr>
                  <th className="py-2 pr-4">Order #</th>
                  <th className="py-2 pr-4">Status</th>
                  <th className="py-2 pr-4">Items</th>
                  <th className="py-2 pr-4">Total</th>
                  <th className="py-2">Created</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-400/10">
                {orders.slice(0, 5).map((o) => (
                  <tr key={o.id} className="hover:bg-slate-800/35">
                    <td className="py-2.5 pr-4 font-mono font-semibold text-white">{o.orderNumber}</td>
                    <td className="py-2.5 pr-4"><StatusBadge status={o.status} /></td>
                    <td className="py-2.5 pr-4 text-slate-300">{o.items?.length ?? 0}</td>
                    <td className="py-2.5 pr-4 font-mono text-slate-100 tabular-nums">
                      {formatCurrency(o.totalAmount, o.currency)}
                    </td>
                    <td className="py-2.5 text-slate-400">{formatDateTime(o.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </PageTransition>
  );
};

const KpiCard: React.FC<{
  label: string;
  value: number;
  icon: React.ComponentType<{ className?: string }>;
  accent: string;
  prefix?: string;
  decimals?: number;
  note?: string;
  to: string;
}> = ({ label, value, icon: Icon, accent, prefix, decimals = 0, note, to }) => (
  <Link to={to} className="glass-panel-hover flex flex-col justify-between p-4">
    <div className="flex items-center justify-between">
      <span className="font-mono text-[10px] uppercase tracking-wider text-slate-400">{label}</span>
      <Icon className={`h-4 w-4 ${accent}`} />
    </div>
    <p className="mt-3 font-display text-2xl font-bold text-white">
      <AnimatedCounter value={value} prefix={prefix} decimals={decimals} />
    </p>
    {note && <span className="mt-1 text-[10px] text-slate-500">{note}</span>}
  </Link>
);
