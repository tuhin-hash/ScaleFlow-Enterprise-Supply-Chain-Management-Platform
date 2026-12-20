import React, { useCallback, useEffect, useState } from 'react';
import { Eye, PackageCheck, Plus, Search, Trash2, XCircle } from 'lucide-react';
import { orderApi, productApi, warehouseApi } from '../api/services';
import { extractApiError, newIdempotencyKey } from '../api/http';
import type {
  Order,
  OrderStatus,
  PaymentMethod,
  Product,
  SimulationMode,
  Warehouse,
} from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { hasRole, PERMISSIONS } from '../auth/rbac';
import { useToast } from '../context/ToastContext';
import { Modal } from '../components/Modal';
import { PageTransition } from '../components/PageTransition';
import {
  AccessNotice,
  EmptyState,
  ErrorBanner,
  LoadingState,
  PageHeader,
  PaginationBar,
} from '../components/StateViews';
import { StatusBadge } from '../components/StatusBadge';
import { formatCurrency, formatDateTime } from '../utils/format';

export const OrdersPage: React.FC = () => {
  const { user } = useAuth();
  const toast = useToast();
  const allowed = hasRole(user?.role, PERMISSIONS.accessOrders);

  const [orders, setOrders] = useState<Order[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [warehouses, setWarehouses] = useState<Warehouse[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [statusFilter, setStatusFilter] = useState<OrderStatus | ''>('');
  const [lookup, setLookup] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [detail, setDetail] = useState<Order | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [cancelTarget, setCancelTarget] = useState<Order | null>(null);
  const [cancelReason, setCancelReason] = useState('');
  const [saving, setSaving] = useState(false);

  const [items, setItems] = useState([{ productId: '', warehouseId: '', quantity: 1 }]);
  const [currency, setCurrency] = useState('USD');
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('SIMULATED_CARD');
  const [simulationMode, setSimulationMode] = useState<SimulationMode>('SUCCESS');
  const [idempKey, setIdempKey] = useState(() => newIdempotencyKey('ord'));

  const loadOrders = useCallback(async () => {
    if (!allowed) return;
    setLoading(true);
    setError(null);
    try {
      const res = await orderApi.list({
        status: statusFilter || undefined,
        page,
        size: 10,
        sortBy: 'createdAt',
        sortDir: 'desc',
      });
      setOrders(res.items);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, [allowed, statusFilter, page]);

  useEffect(() => {
    void loadOrders();
  }, [loadOrders]);

  useEffect(() => {
    if (!allowed) return;
    Promise.allSettled([productApi.search({ active: true, size: 50 }), warehouseApi.list()]).then(
      ([pRes, wRes]) => {
        if (pRes.status === 'fulfilled') setProducts(pRes.value.items);
        if (wRes.status === 'fulfilled') setWarehouses(wRes.value);
      }
    );
  }, [allowed]);

  const handleLookup = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!lookup.trim()) return;
    try {
      const found = await orderApi.getByNumber(lookup.trim());
      setDetail(found);
    } catch (err) {
      toast.error('Order lookup failed', extractApiError(err).message);
    }
  };

  const openWizard = () => {
    setItems([
      {
        productId: products[0]?.id ?? '',
        warehouseId: warehouses[0]?.id ?? '',
        quantity: 1,
      },
    ]);
    setIdempKey(newIdempotencyKey('ord'));
    setCreateOpen(true);
  };

  const handleCreateOrder = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      const created = await orderApi.create(
        {
          items: items.map((i) => ({
            productId: i.productId,
            warehouseId: i.warehouseId,
            quantity: Number(i.quantity),
          })),
          currency,
          paymentMethod,
          simulationMode,
        },
        idempKey
      );
      toast.success(`Order ${created.orderNumber}`, `Status: ${created.status}`);
      setCreateOpen(false);
      setDetail(created);
      await loadOrders();
    } catch (err) {
      const apiErr = extractApiError(err);
      toast.error('Order Saga failed / compensated', apiErr.message);
      await loadOrders();
    } finally {
      setSaving(false);
    }
  };

  const handleCancelOrder = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!cancelTarget) return;
    setSaving(true);
    try {
      const updated = await orderApi.cancel(cancelTarget.id, cancelReason.trim() || undefined);
      toast.success('Order cancelled', `${updated.orderNumber} refunded & stock released`);
      setCancelTarget(null);
      setCancelReason('');
      setDetail(updated);
      await loadOrders();
    } catch (err) {
      toast.error('Cancellation failed', extractApiError(err).message);
    } finally {
      setSaving(false);
    }
  };

  if (!allowed) {
    return (
      <PageTransition>
        <PageHeader title="Orders" />
        <AccessNotice roleRequired="CUSTOMER or ADMIN" />
      </PageTransition>
    );
  }

  return (
    <PageTransition>
      <PageHeader
        eyebrow="Order Service · Port 8083 · Saga Orchestration"
        title="Orders & Saga Lifecycle"
        subtitle="Server-priced orders with inventory reservation, simulated payment settlement, and idempotent compensation."
        actions={
          <button
            onClick={openWizard}
            disabled={products.length === 0 || warehouses.length === 0}
            className="btn-primary text-xs"
          >
            <Plus className="h-3.5 w-3.5" /> Create Order Saga
          </button>
        }
      />

      {error && <ErrorBanner message={error} onRetry={loadOrders} className="mb-5" />}

      <div className="glass-panel p-5">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2.5">
            <select
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as OrderStatus | '');
                setPage(0);
              }}
              className="input-field w-auto text-xs"
            >
              <option value="">All Statuses</option>
              {(['PENDING', 'PAYMENT_PENDING', 'CONFIRMED', 'CANCELLED', 'FAILED'] as OrderStatus[]).map(
                (s) => (
                  <option key={s} value={s}>
                    {s}
                  </option>
                )
              )}
            </select>
          </div>
          <form onSubmit={handleLookup} className="flex items-center gap-2">
            <div className="relative">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-500" />
              <input
                value={lookup}
                onChange={(e) => setLookup(e.target.value)}
                placeholder="Lookup ORD-…"
                className="input-field py-2 pl-8 font-mono text-xs"
              />
            </div>
            <button type="submit" className="btn-secondary py-2 text-xs">
              Find
            </button>
          </form>
        </div>

        {loading ? (
          <LoadingState label="Loading orders…" />
        ) : orders.length === 0 ? (
          <EmptyState
            icon={<PackageCheck className="h-6 w-6" />}
            title="No orders found"
            description="Create an order to trigger inventory reservation and payment simulation."
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-400/10 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                <tr>
                  <th className="py-2.5 pr-4">Order #</th>
                  <th className="py-2.5 pr-4">Status</th>
                  <th className="py-2.5 pr-4">Items</th>
                  <th className="py-2.5 pr-4">Total</th>
                  <th className="py-2.5 pr-4">Created</th>
                  <th className="py-2.5 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-400/10">
                {orders.map((o) => (
                  <tr key={o.id} className="hover:bg-slate-800/35">
                    <td className="py-3 pr-4 font-mono font-semibold text-white">{o.orderNumber}</td>
                    <td className="py-3 pr-4">
                      <StatusBadge status={o.status} />
                      {o.compensationRequired && (
                        <span className="ml-2 text-[10px] font-semibold text-red-300">
                          Needs compensation
                        </span>
                      )}
                    </td>
                    <td className="py-3 pr-4 text-slate-300">{o.items?.length ?? 0}</td>
                    <td className="py-3 pr-4 font-mono text-slate-100 tabular-nums">
                      {formatCurrency(o.totalAmount, o.currency)}
                    </td>
                    <td className="py-3 pr-4 text-slate-400">{formatDateTime(o.createdAt)}</td>
                    <td className="py-3 text-right">
                      <div className="inline-flex items-center gap-1.5">
                        <button
                          onClick={() => setDetail(o)}
                          className="btn-ghost px-2 py-1 text-xs"
                        >
                          <Eye className="h-3.5 w-3.5" /> Inspect
                        </button>
                        {(o.status === 'CONFIRMED' || o.status === 'PENDING' || o.status === 'PAYMENT_PENDING') && (
                          <button
                            onClick={() => {
                              setCancelTarget(o);
                              setCancelReason('');
                            }}
                            className="btn-danger px-2.5 py-1 text-xs"
                          >
                            <XCircle className="h-3.5 w-3.5" /> Cancel
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <PaginationBar
          page={page}
          totalPages={totalPages}
          totalElements={totalElements}
          onPageChange={setPage}
        />
      </div>

      {/* Create Order Saga Modal */}
      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Create Order (Saga Orchestration)"
        subtitle="Prices are calculated strictly on the server. Payment uses simulation mode only."
        size="xl"
      >
        <form onSubmit={handleCreateOrder} className="space-y-4">
          <div className="space-y-2.5">
            <div className="flex items-center justify-between">
              <span className="label-text mb-0">Order Line Items</span>
              <button
                type="button"
                onClick={() =>
                  setItems([
                    ...items,
                    {
                      productId: products[0]?.id ?? '',
                      warehouseId: warehouses[0]?.id ?? '',
                      quantity: 1,
                    },
                  ])
                }
                className="btn-ghost text-xs text-sf-cyan"
              >
                <Plus className="h-3.5 w-3.5" /> Add Line
              </button>
            </div>
            {items.map((row, idx) => (
              <div
                key={idx}
                className="grid grid-cols-1 gap-2 rounded-lg border border-slate-400/15 bg-sf-charcoal/50 p-3 sm:grid-cols-12"
              >
                <select
                  required
                  value={row.productId}
                  onChange={(e) => {
                    const next = [...items];
                    next[idx] = { ...next[idx], productId: e.target.value };
                    setItems(next);
                  }}
                  className="input-field text-xs sm:col-span-5"
                >
                  {products.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.sku} — {p.name} ({formatCurrency(p.unitPrice)})
                    </option>
                  ))}
                </select>
                <select
                  required
                  value={row.warehouseId}
                  onChange={(e) => {
                    const next = [...items];
                    next[idx] = { ...next[idx], warehouseId: e.target.value };
                    setItems(next);
                  }}
                  className="input-field text-xs sm:col-span-4"
                >
                  {warehouses.map((w) => (
                    <option key={w.id} value={w.id}>
                      {w.name} ({w.code})
                    </option>
                  ))}
                </select>
                <input
                  required
                  type="number"
                  min={1}
                  max={10000}
                  value={row.quantity}
                  onChange={(e) => {
                    const next = [...items];
                    next[idx] = { ...next[idx], quantity: Number(e.target.value) };
                    setItems(next);
                  }}
                  className="input-field font-mono text-xs sm:col-span-2"
                />
                {items.length > 1 && (
                  <button
                    type="button"
                    onClick={() => setItems(items.filter((_, i) => i !== idx))}
                    className="flex items-center justify-center rounded-lg text-red-400 hover:bg-red-500/15 sm:col-span-1"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                )}
              </div>
            ))}
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
            <div>
              <label className="label-text">Currency</label>
              <input
                value={currency}
                maxLength={3}
                minLength={3}
                onChange={(e) => setCurrency(e.target.value.toUpperCase())}
                className="input-field font-mono text-xs"
              />
            </div>
            <div>
              <label className="label-text">Payment Method (Simulated)</label>
              <select
                value={paymentMethod}
                onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}
                className="input-field text-xs"
              >
                <option value="SIMULATED_CARD">SIMULATED_CARD</option>
                <option value="SIMULATED_UPI">SIMULATED_UPI</option>
                <option value="SIMULATED_BANK_TRANSFER">SIMULATED_BANK_TRANSFER</option>
              </select>
            </div>
            <div>
              <label className="label-text">Simulation Outcome</label>
              <select
                value={simulationMode}
                onChange={(e) => setSimulationMode(e.target.value as SimulationMode)}
                className="input-field text-xs"
              >
                <option value="SUCCESS">SUCCESS (Confirm Order)</option>
                <option value="DECLINED">DECLINED (Trigger Compensation)</option>
                <option value="TIMEOUT">TIMEOUT</option>
                <option value="FAILURE">FAILURE</option>
              </select>
            </div>
          </div>

          <div>
            <label className="label-text">Idempotency-Key Header</label>
            <input
              required
              value={idempKey}
              onChange={(e) => setIdempKey(e.target.value)}
              className="input-field font-mono text-xs"
            />
          </div>

          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCreateOpen(false)} className="btn-secondary text-xs">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="btn-primary text-xs">
              {saving ? 'Executing Saga…' : 'Submit Order'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Order Detail Modal */}
      <Modal
        open={Boolean(detail)}
        onClose={() => setDetail(null)}
        title={detail ? `Order ${detail.orderNumber}` : 'Order'}
        subtitle={detail ? `ID: ${detail.id}` : undefined}
        size="xl"
      >
        {detail && (
          <div className="space-y-5 text-xs">
            <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-400/15 bg-sf-charcoal/60 p-4">
              <div className="flex items-center gap-3">
                <StatusBadge status={detail.status} />
                <span className="font-mono text-slate-400">Key: {detail.idempotencyKey}</span>
              </div>
              <p className="font-display text-xl font-bold text-white tabular-nums">
                {formatCurrency(detail.totalAmount, detail.currency)}
              </p>
            </div>

            {detail.failureReason && (
              <div className="rounded-lg border border-red-500/35 bg-red-950/35 p-3 text-red-200">
                Failure reason: {detail.failureReason}
              </div>
            )}

            <div>
              <h4 className="mb-2 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                Item Snapshots
              </h4>
              <div className="overflow-x-auto rounded-lg border border-slate-400/10">
                <table className="w-full text-left">
                  <thead className="bg-sf-graphite font-mono text-[10px] uppercase text-slate-400">
                    <tr>
                      <th className="px-3 py-2">SKU</th>
                      <th className="px-3 py-2">Product</th>
                      <th className="px-3 py-2">Qty</th>
                      <th className="px-3 py-2">Unit Price</th>
                      <th className="px-3 py-2 text-right">Line Total</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-400/10">
                    {detail.items.map((it) => (
                      <tr key={it.id}>
                        <td className="px-3 py-2 font-mono text-sf-cyan">{it.skuSnapshot}</td>
                        <td className="px-3 py-2 text-slate-200">{it.productNameSnapshot}</td>
                        <td className="px-3 py-2 tabular-nums">{it.quantity}</td>
                        <td className="px-3 py-2 font-mono tabular-nums">
                          {formatCurrency(it.unitPrice, detail.currency)}
                        </td>
                        <td className="px-3 py-2 text-right font-mono font-semibold text-white tabular-nums">
                          {formatCurrency(it.lineTotal, detail.currency)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>

            <div>
              <h4 className="mb-2 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                Status History Timeline
              </h4>
              <div className="space-y-2 border-l border-slate-400/20 pl-4">
                {(detail.history ?? []).map((h) => (
                  <div key={h.id} className="relative rounded-lg border border-slate-400/10 bg-sf-graphite/60 p-3">
                    <span className="absolute -left-[21px] top-4 h-2.5 w-2.5 rounded-full bg-sf-orange" />
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <StatusBadge status={h.newStatus} />
                      <span className="font-mono text-[10px] text-slate-400">
                        {formatDateTime(h.createdAt)}
                      </span>
                    </div>
                    {h.reason && <p className="mt-1 text-slate-300">{h.reason}</p>}
                  </div>
                ))}
              </div>
            </div>
          </div>
        )}
      </Modal>

      {/* Cancel Order Modal */}
      <Modal
        open={Boolean(cancelTarget)}
        onClose={() => setCancelTarget(null)}
        title={`Cancel ${cancelTarget?.orderNumber ?? ''}`}
        subtitle="Refunds payment (if settled) and idempotently releases reserved inventory."
        size="md"
      >
        <form onSubmit={handleCancelOrder} className="space-y-4">
          <div>
            <label className="label-text">Cancellation Reason</label>
            <textarea
              rows={3}
              value={cancelReason}
              onChange={(e) => setCancelReason(e.target.value)}
              className="input-field"
              placeholder="Customer requested cancellation"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setCancelTarget(null)} className="btn-secondary text-xs">
              Keep Order
            </button>
            <button type="submit" disabled={saving} className="btn-danger text-xs">
              {saving ? 'Cancelling…' : 'Confirm Cancel & Refund'}
            </button>
          </div>
        </form>
      </Modal>
    </PageTransition>
  );
};
